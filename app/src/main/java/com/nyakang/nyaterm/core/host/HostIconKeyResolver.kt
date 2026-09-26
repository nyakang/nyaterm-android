package com.nyakang.nyaterm.core.host

/**
 * Stable connection icon key semantics shared with the desktop NyaTerm implementation.
 *
 * Keep the stored keys platform-neutral so .nya import/export and future sync do not
 * need Android-specific migrations.
 */
object HostIconKeyResolver {
    private val aliases = mapOf(
        "alibaba-cloudlinux" to "alibaba-cloud-linux",
        "alibabacloudlinux" to "alibaba-cloud-linux",
        "alibaba-linux" to "alibaba-cloud-linux",
        "almalinux" to "alma",
        "alma-linux" to "alma",
        "alpine-linux" to "alpine",
        "alpinelinux" to "alpine",
        "anolisos" to "anolis",
        "anolis-os" to "anolis",
        "archlinux" to "arch",
        "arch-linux" to "arch",
        "amazon" to "aws",
        "amazon-linux" to "aws",
        "amazonlinux" to "aws",
        "aws-linux" to "aws",
        "deepin-a" to "deepin",
        "command-prompt" to "cmd",
        "commandprompt" to "cmd",
        "gitbash" to "git",
        "git-bash" to "git",
        "huawei-cloud" to "huawei",
        "huaweicloud" to "huawei",
        "kali-linux" to "kali",
        "kalilinux" to "kali",
        "linuxmint" to "mint",
        "linux-mint" to "mint",
        "nix-os" to "nixos",
        "open-euler" to "openeuler",
        "open-suse" to "opensuse",
        "open-wrt" to "openwrt",
        "raspberry" to "raspberrypi",
        "raspberry-pi" to "raspberrypi",
        "rocky-linux" to "rocky",
        "rockylinux" to "rocky",
        "tencent" to "tencentos",
        "tencent-os" to "tencentos",
        "tencentlinux" to "tencentos",
        "ps" to "powershell",
        "pwsh" to "powershell",
        "power-shell" to "powershell",
    )

    fun normalize(iconKey: String?): String? {
        val trimmed = iconKey?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (trimmed.startsWith("data:image/", ignoreCase = true)) return null
        val normalized = trimmed
            .replace(Regex("\\.svg$", RegexOption.IGNORE_CASE), "")
            .replace('_', '-')
            .lowercase()
        return aliases[normalized] ?: normalized
    }

    fun inferFromRemoteSystem(os: String?, arch: String?): String? {
        val text = buildString {
            os?.trim()?.takeIf(String::isNotEmpty)?.let(::append)
            arch?.trim()?.takeIf(String::isNotEmpty)?.let {
                if (isNotEmpty()) append(' ')
                append(it)
            }
        }
            .replace(Regex("[_./]"), "-")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()

        if (text.isEmpty()) return null

        val distroMatches = listOf(
            listOf("alibaba cloud linux", "alibaba-cloud-linux", "aliyun linux", "alinux") to
                "alibaba-cloud-linux",
            listOf("amazon linux", "amzn", "aws linux") to "aws",
            listOf("alma linux", "almalinux") to "alma",
            listOf("alpine") to "alpine",
            listOf("anolis") to "anolis",
            listOf("arch linux", "arch-linux", "archlinux", "arch") to "arch",
            listOf("centos", "cent os") to "centos",
            listOf("debian") to "debian",
            listOf("deepin") to "deepin",
            listOf("fedora") to "fedora",
            listOf("huawei", "opencloudos") to "huawei",
            listOf("kali") to "kali",
            listOf("kylin") to "kylin",
            listOf("linux mint", "linuxmint") to "mint",
            listOf("nixos", "nix os") to "nixos",
            listOf("open euler", "openeuler") to "openeuler",
            listOf("openwrt", "open-wrt") to "openwrt",
            listOf("opensuse", "open suse", "sles", "suse") to "opensuse",
            listOf("rocky") to "rocky",
            listOf("tencent", "tlinux") to "tencentos",
            listOf("ubuntu") to "ubuntu",
            listOf("uniontech", "uos") to "uos",
        )

        distroMatches.forEach { (needles, iconKey) ->
            if (needles.any { needle -> matchesRemoteSystemToken(text, needle) }) {
                return iconKey
            }
        }

        return when {
            text.contains("windows") || text.contains("mingw") || text.contains("msys") -> "windows"
            text.contains("darwin") ||
                text.contains("macos") ||
                text.contains("mac os") ||
                text.contains("os x") -> "apple"
            text.contains("linux") || text.contains("gnu") -> "linux"
            else -> null
        }
    }

    private fun matchesRemoteSystemToken(text: String, needle: String): Boolean {
        if (needle.all { it.isLetterOrDigit() }) {
            return Regex("(^|[^a-z0-9])${Regex.escape(needle)}([^a-z0-9]|$)")
                .containsMatchIn(text)
        }
        return text.contains(needle)
    }
}
