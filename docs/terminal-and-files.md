# Terminal and remote files

## Terminal settings

Choose 5–32 sp in Terminal settings or pinch in the session. In Input settings, expand Key layout, select a row and tap keys in the horizontal picker. Drag within a row to reorder, tap to remove, or select + to start another row. Arrow keys repeat while held. The default delay is 400 ms and the interval is 60 ms.

Command panel opacity controls the terminal sheet and command cards. Enable Send on tap separately for each command. Execute sends a trailing Enter and Append sends only the configured text. Embedded newlines can execute commands in either mode. Parameters still open the preview.

## SSH

In the host editor, enable Run after login and enter commands. The delay starts after the shell is connected and the tmux command is queued. A delay cannot guarantee that an interactive program is ready. Separate Exec runs outside the terminal and reports its exit code. Reconnect is opt-in. Avoid putting credentials in scripts because the script is stored with the host.

Port forwarding defaults to IPv4 loopback. Choose IPv6 or both families as needed. Listening on all interfaces may expose the service to other devices. Server policy controls remote listeners. Local forwards resolve the destination on the server and remote forwards resolve it on Android.

## Files

When SFTP is unavailable, NyaTerm retries over SSH with shell commands and SCP. The fallback needs a Unix shell and utilities including stat. Without scp it streams data with cat. On OpenWrt, install openssh-sftp-server for SFTP. A second login may require a fresh one-time password.

Open a symbolic link to navigate to the resolved directory or edit its target. Rename and delete operate on the link itself. Change permissions accepts three octal digits or owner, group and other checkboxes. Special bits are preserved. Recursive changes use separate directory and file modes and skip links. Stopping does not undo completed changes.
