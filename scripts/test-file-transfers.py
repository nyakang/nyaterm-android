#!/usr/bin/env python3
"""Run file-transfer tests against disposable OpenSSH, optionally an isolated Android app.

Requires Python 3, OpenSSH server/client, and (for --device) adb plus an Android 31+ device.
The server authenticates only with a temporary key and listens on loopback. The Android
application uses .transferaudit, so the normal app's installation and data are preserved.
"""
import argparse
import base64
import getpass
import os
from pathlib import Path
import socket
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parent.parent
APP_ID = "com.nyakang.nyaterm.transferaudit"


def run(*args, **kwargs):
    return subprocess.run(args, cwd=ROOT, check=True, **kwargs)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", metavar="ADB_SERIAL", help="also run Android instrumentation in a disposable app")
    parser.add_argument("--release", action="store_true", help="test the minified release variant with a disposable debug signature")
    parser.add_argument("--editor", action="store_true", help="run editor instrumentation instead of transfer instrumentation")
    parser.add_argument("--workspace", action="store_true", help="run session workflow and reconnect instrumentation")
    parser.add_argument("--ui", action="store_true", help="run settings navigation, security dialogs, theme and command-list UI checks")
    parser.add_argument("--commands", action="store_true", help="run quick-command import, UI and SSH instrumentation")
    parser.add_argument("--skip-unit", action="store_true", help="only run device checks")
    parser.add_argument("--all-unit", action="store_true", help="run the full application unit-test suite")
    options = parser.parse_args()
    if sum((options.editor, options.workspace, options.commands, options.ui)) > 1:
        parser.error("choose one of --editor, --workspace, --commands or --ui")
    if options.release and not options.device:
        parser.error("--release requires --device")
    if options.skip_unit and not options.device:
        parser.error("--skip-unit requires --device")
    with tempfile.TemporaryDirectory(prefix="nyaterm-transfer-tests-") as temporary:
        directory = Path(temporary)
        host_key, client_key = directory / "host", directory / "client"
        for key in (host_key, client_key):
            run("ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", str(key))
        with socket.socket() as available:
            available.bind(("127.0.0.1", 0))
            port = available.getsockname()[1]
        config = directory / "sshd_config"
        config.write_text(f"""Port {port}
ListenAddress 127.0.0.1
HostKey {host_key}
PidFile {directory / 'pid'}
AuthorizedKeysFile {client_key}.pub
StrictModes no
PermitRootLogin prohibit-password
PasswordAuthentication no
KbdInteractiveAuthentication no
UsePAM no
Subsystem sftp internal-sftp
LogLevel ERROR
""")
        with (directory / "sshd.log").open("w+") as log:
            # sshd may signal its process group during shutdown; isolate it from this runner.
            server = subprocess.Popen(
                ["/usr/sbin/sshd", "-D", "-e", "-f", str(config)],
                stdout=log, stderr=log, start_new_session=True,
            )
            try:
                for _ in range(100):
                    if server.poll() is not None:
                        log.seek(0)
                        raise RuntimeError(log.read())
                    try:
                        with socket.create_connection(("127.0.0.1", port), timeout=0.1):
                            break
                    except OSError:
                        time.sleep(0.05)
                else:
                    raise RuntimeError("Temporary SSH server did not start")
                environment = dict(os.environ, NYATERM_SFTP_TEST_PORT=str(port), NYATERM_SFTP_TEST_IDENTITY=str(client_key))
                if not options.skip_unit:
                    selection = [] if options.all_unit else (["--tests", "com.nyakang.nyaterm.ui.*"] if options.ui else ["--tests", "com.nyakang.nyaterm.core.commands.*", "--tests", "com.nyakang.nyaterm.core.backup.*"] if options.commands else ["--tests", "com.nyakang.nyaterm.core.files.*"])
                    run("./gradlew", ":app:testDebugUnitTest", "--rerun", *selection, "--console=plain", env=environment)
                if options.device:
                    run_device(options.device, directory, client_key, port, options.editor, options.release, options.workspace, options.commands, options.ui)
            finally:
                server.terminate()
                server.wait(timeout=10)


def run_device(serial, directory, client_key, port, editor=False, release=False, workspace=False, commands=False, ui=False):
    adb = ["adb", "-s", serial]
    # Never replace even a pre-existing audit app: each run owns only its new installations.
    for package in (APP_ID, APP_ID + ".test"):
        existing = subprocess.run([*adb, "shell", "pm", "path", package], capture_output=True, text=True)
        if existing.stdout.strip():
            raise RuntimeError(f"Remove the previous test installation first: {package}")
    init_script = directory / "isolated-app.gradle"
    test_rules = directory / "instrumentation.pro"
    test_rules.write_text(
        "-keep class androidx.tracing.** { *; }\n"
        "-keep class kotlin.** { *; }\n"
        "-keep class kotlinx.** { *; }\n"
        "-keep,allowobfuscation class androidx.** { public *; }\n"
        # White-box instrumentation calls app APIs that production R8 can inline/remove.
        "-keep,allowobfuscation class com.nyakang.nyaterm.** { *; }\n"
        "-keepclassmembers,allowobfuscation class io.github.rosemoe.sora.** { public *; }\n"
    )
    init_script.write_text("""allprojects {
    plugins.withId('com.android.application') {
        androidComponents.finalizeDsl { extension ->
            extension.defaultConfig.applicationId = 'com.nyakang.nyaterm.transferaudit'
            RELEASE_CONFIGURATION
        }
    }
}
""".replace("RELEASE_CONFIGURATION", f"extension.testBuildType = 'release'; extension.buildTypes.release.signingConfig = extension.signingConfigs.debug; extension.buildTypes.release.proguardFile('{test_rules}')" if release else ""))
    variant = "Release" if release else "Debug"
    run("./gradlew", "--no-daemon", "-Dorg.gradle.jvmargs=-Xmx4096m", f":app:assemble{variant}", f":app:assemble{variant}AndroidTest", "-I", str(init_script), "--console=plain")
    remote = directory / "remote"
    remote.mkdir()
    (remote / "remote.txt").write_text("device-transfer-test")
    (remote / "editor.yaml").write_bytes("name: initial\r\n".encode())
    installed = []
    reversed_port = False
    try:
        for package, apk in (
            (APP_ID, f"app/build/outputs/apk/{variant.lower()}/app-{variant.lower()}.apk"),
            (APP_ID + ".test", f"app/build/outputs/apk/androidTest/{variant.lower()}/app-{variant.lower()}-androidTest.apk"),
        ):
            run(*adb, "install", "-t", str(ROOT / apk))
            installed.append(package)
        run(*adb, "shell", "pm", "grant", APP_ID, "android.permission.POST_NOTIFICATIONS")
        run(*adb, "reverse", f"tcp:{port}", f"tcp:{port}")
        reversed_port = True
        sample_arguments = []
        if commands and os.environ.get("NYATERM_TEST_BACKUP") and os.environ.get("NYATERM_TEST_PASSWORD"):
            remote_sample = f"/sdcard/Android/data/{APP_ID}/files/commands-sample.nya"
            run(*adb, "shell", "mkdir", "-p", f"/sdcard/Android/data/{APP_ID}/files")
            run(*adb, "push", os.environ["NYATERM_TEST_BACKUP"], remote_sample)
            sample_arguments = ["-e", "samplePassword", os.environ["NYATERM_TEST_PASSWORD"]]
        # Never print the invocation: it can contain the supplied backup password.

        result = subprocess.run([
            *adb, "shell", "am", "instrument", "-w", "-r",
            "-e", "class", ("com.nyakang.nyaterm.ui.settings.SettingsUiDeviceTest,com.nyakang.nyaterm.ui.security.SecurityUiDeviceTest" if ui else "com.nyakang.nyaterm.ui.commands.QuickCommandsDeviceTest" if commands else "com.nyakang.nyaterm.ui.workspace.WorkspaceDeviceTest" if workspace else "com.nyakang.nyaterm.ui.files.editor.RemoteEditorDeviceTest" if editor else "com.nyakang.nyaterm.core.files.FileTransferDeviceTest"),
            "-e", "sftpPort", str(port),
            "-e", "sftpUser", getpass.getuser(),
            "-e", "sftpKey", base64.b64encode(client_key.read_bytes()).decode(),
            "-e", "remoteDirectory", str(remote),
            *sample_arguments,
            APP_ID + ".test/androidx.test.runner.AndroidJUnitRunner",
        ], capture_output=True, text=True, timeout=240)
        report = ROOT / ("app/build/reports/settings-ui-device-tests.txt" if ui else "app/build/reports/quick-commands-device-tests.txt" if commands else "app/build/reports/workspace-device-tests.txt" if workspace else "app/build/reports/editor-device-tests.txt" if editor else "app/build/reports/file-transfer-device-tests.txt")
        report.parent.mkdir(parents=True, exist_ok=True)
        report.write_text(result.stdout)
        print(result.stdout, flush=True)
        if editor:
            subprocess.run([*adb, "pull", f"/sdcard/Android/data/{APP_ID}/files/editor.png", str(ROOT / "app/build/reports/editor-device.png")], check=False, capture_output=True)
            subprocess.run([*adb, "pull", f"/sdcard/Android/data/{APP_ID}/files/editor-performance.txt", str(ROOT / "app/build/reports/editor-performance.txt")], check=False, capture_output=True)
        if workspace:
            for name in ("workspace-agent-offline", "workspace-files", "workspace-terminal", "workspace-failure", "workspace-hosts-material", "workspace-hosts-miuix", "workspace-tunnels-material", "workspace-tunnels-miuix"):
                subprocess.run([*adb, "pull", f"/sdcard/Android/data/{APP_ID}/files/{name}.png", str(ROOT / f"app/build/reports/{name}.png")], check=False, capture_output=True)
        if commands:
            for name in ("terminal-extra-keys", "quick-commands-sheet", "quick-commands-failure", "quick-commands-material", "quick-commands-miuix", "quick-command-preview-material", "quick-command-preview-miuix"):
                subprocess.run([*adb, "pull", f"/sdcard/Android/data/{APP_ID}/files/{name}.png", str(ROOT / f"app/build/reports/{name}.png")], check=False, capture_output=True)
        if ui:
            screenshots = ROOT / "app/build/reports/settings-ui"
            screenshots.mkdir(parents=True, exist_ok=True)
            subprocess.run([*adb, "pull", f"/sdcard/Android/data/{APP_ID}/files/.", str(screenshots)], check=False, capture_output=True)
        expected = "OK (11 tests)" if ui else "OK (4 tests)" if commands else "OK (9 tests)" if workspace else "OK (4 tests)" if editor else "OK (6 tests)"
        if result.returncode or expected not in result.stdout:
            raise RuntimeError("Android instrumentation failed; see output above")
        if commands and sample_arguments:
            run(*adb, "shell", "am", "force-stop", APP_ID)
            restarted = subprocess.run([
                *adb, "shell", "am", "instrument", "-w", "-r", "-e", "class",
                "com.nyakang.nyaterm.ui.commands.QuickCommandsDeviceTest#realEncryptedSampleImportsWithoutHostsAndPersistsAcrossRepositoryReload",
                "-e", "verifyRestart", "true", *sample_arguments,
                APP_ID + ".test/androidx.test.runner.AndroidJUnitRunner",
            ], capture_output=True, text=True, timeout=90)
            with report.open("a") as output:
                output.write("\nAfter process restart:\n" + restarted.stdout)
            print(restarted.stdout, flush=True)
            if restarted.returncode or "OK (1 test)" not in restarted.stdout:
                raise RuntimeError("Command-library persistence after restart failed")
        if editor:
            for method in ("prepareDraft", "recoverDraft"):
                if method == "recoverDraft":
                    run(*adb, "shell", "am", "force-stop", APP_ID)
                process_result = subprocess.run([
                    *adb, "shell", "am", "instrument", "-w", "-r", "-e", "class",
                    f"com.nyakang.nyaterm.ui.files.editor.EditorProcessDeathTest#{method}",
                    APP_ID + ".test/androidx.test.runner.AndroidJUnitRunner",
                ], capture_output=True, text=True, timeout=60)
                with report.open("a") as output:
                    output.write(process_result.stdout)
                print(process_result.stdout, flush=True)
                if process_result.returncode or "OK (1 test)" not in process_result.stdout:
                    raise RuntimeError(f"Editor process recovery test failed: {method}")
    finally:
        if reversed_port:
            subprocess.run([*adb, "reverse", "--remove", f"tcp:{port}"], check=False)
        for package in reversed(installed):
            subprocess.run([*adb, "uninstall", package], check=False)


if __name__ == "__main__":
    main()
