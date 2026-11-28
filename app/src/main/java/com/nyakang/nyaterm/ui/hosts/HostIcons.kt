package com.nyakang.nyaterm.ui.hosts

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.host.HostIconKeyResolver
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole

internal data class HostIconSpec(
    val key: String,
    val label: String,
    val imageVector: ImageVector,
    val tint: Color,
)

internal object HostIconRegistry {
    private val drawableByKey = mapOf(
        "alibaba-cloud-linux" to R.drawable.ic_host_alibaba_cloud_linux,
        "alma" to R.drawable.ic_host_alma,
        "alpine" to R.drawable.ic_host_alpine,
        "android" to R.drawable.ic_host_android,
        "anolis" to R.drawable.ic_host_anolis,
        "apple" to R.drawable.ic_host_apple,
        "arch" to R.drawable.ic_host_arch,
        "aws" to R.drawable.ic_host_aws,
        "centos" to R.drawable.ic_host_centos,
        "debian" to R.drawable.ic_host_debian,
        "deepin" to R.drawable.ic_host_deepin,
        "fedora" to R.drawable.ic_host_fedora,
        "gentoo" to R.drawable.ic_host_gentoo,
        "h3c" to R.drawable.ic_host_h3c,
        "huawei" to R.drawable.ic_host_huawei,
        "k8s" to R.drawable.ic_host_k8s,
        "kali" to R.drawable.ic_host_kali,
        "kylin" to R.drawable.ic_host_kylin,
        "linux" to R.drawable.ic_host_linux,
        "manjaro" to R.drawable.ic_host_manjaro,
        "mint" to R.drawable.ic_host_mint,
        "nixos" to R.drawable.ic_host_nixos,
        "openeuler" to R.drawable.ic_host_openeuler,
        "opensuse" to R.drawable.ic_host_opensuse,
        "powershell" to R.drawable.ic_host_powershell,
        "raspberrypi" to R.drawable.ic_host_raspberrypi,
        "rocky" to R.drawable.ic_host_rocky,
        "tencentos" to R.drawable.ic_host_tencentos,
        "ubuntu" to R.drawable.ic_host_ubuntu,
        "windows" to R.drawable.ic_host_windows,
    )

    private val specs = listOf(
        HostIconSpec("server", "Server", Icons.Outlined.Dns, Color(0xFF60A5FA)),
        HostIconSpec("server-emerald", "Server · Emerald", Icons.Outlined.Dns, Color(0xFF34D399)),
        HostIconSpec("server-amber", "Server · Amber", Icons.Outlined.Dns, Color(0xFFFBBF24)),
        HostIconSpec("server-rose", "Server · Rose", Icons.Outlined.Dns, Color(0xFFFB7185)),
        HostIconSpec("server-violet", "Server · Violet", Icons.Outlined.Dns, Color(0xFFA78BFA)),
        HostIconSpec("server-cyan", "Server · Cyan", Icons.Outlined.Dns, Color(0xFF22D3EE)),
        HostIconSpec("server-slate", "Server · Slate", Icons.Outlined.Dns, Color(0xFF94A3B8)),
        HostIconSpec("linux", "Linux", Icons.Outlined.Terminal, Color(0xFF6B7280)),
        HostIconSpec("linux-default", "Linux · Blue", Icons.Outlined.Terminal, Color(0xFF60A5FA)),
        HostIconSpec("linux-emerald", "Linux · Emerald", Icons.Outlined.Terminal, Color(0xFF34D399)),
        HostIconSpec("linux-amber", "Linux · Amber", Icons.Outlined.Terminal, Color(0xFFFBBF24)),
        HostIconSpec("linux-rose", "Linux · Rose", Icons.Outlined.Terminal, Color(0xFFFB7185)),
        HostIconSpec("linux-violet", "Linux · Violet", Icons.Outlined.Terminal, Color(0xFFA78BFA)),
        HostIconSpec("linux-cyan", "Linux · Cyan", Icons.Outlined.Terminal, Color(0xFF22D3EE)),
        HostIconSpec("linux-slate", "Linux · Slate", Icons.Outlined.Terminal, Color(0xFF94A3B8)),
        HostIconSpec("ubuntu", "Ubuntu", Icons.Outlined.Terminal, Color(0xFFE95420)),
        HostIconSpec("debian", "Debian", Icons.Outlined.Terminal, Color(0xFFA81D33)),
        HostIconSpec("centos", "CentOS", Icons.Outlined.Terminal, Color(0xFF262577)),
        HostIconSpec("fedora", "Fedora", Icons.Outlined.Terminal, Color(0xFF3C4FB1)),
        HostIconSpec("arch", "Arch Linux", Icons.Outlined.Terminal, Color(0xFF1793D1)),
        HostIconSpec("manjaro", "Manjaro", Icons.Outlined.Terminal, Color(0xFF35BF5C)),
        HostIconSpec("opensuse", "openSUSE", Icons.Outlined.Terminal, Color(0xFF73BA25)),
        HostIconSpec("rocky", "Rocky Linux", Icons.Outlined.Terminal, Color(0xFF10B981)),
        HostIconSpec("alma", "AlmaLinux", Icons.Outlined.Terminal, Color(0xFF0F4266)),
        HostIconSpec("alpine", "Alpine Linux", Icons.Outlined.Terminal, Color(0xFF0D597F)),
        HostIconSpec("kali", "Kali Linux", Icons.Outlined.Terminal, Color(0xFF367BF0)),
        HostIconSpec("mint", "Linux Mint", Icons.Outlined.Terminal, Color(0xFF87CF3E)),
        HostIconSpec("nixos", "NixOS", Icons.Outlined.Terminal, Color(0xFF5277C3)),
        HostIconSpec("gentoo", "Gentoo", Icons.Outlined.Terminal, Color(0xFF54487A)),
        HostIconSpec("openwrt", "OpenWrt", Icons.Outlined.Router, Color(0xFF00ACE2)),
        HostIconSpec("raspberrypi", "Raspberry Pi", Icons.Outlined.Terminal, Color(0xFFC51A4A)),
        HostIconSpec("windows", "Windows", Icons.Outlined.DesktopWindows, Color(0xFF0078D7)),
        HostIconSpec("apple", "macOS", Icons.Outlined.LaptopMac, Color(0xFF6B7280)),
        HostIconSpec("android", "Android", Icons.Outlined.PhoneAndroid, Color(0xFF3DDC84)),
        HostIconSpec("alibaba-cloud-linux", "Alibaba Cloud Linux", Icons.Outlined.Cloud, Color(0xFFFF6A00)),
        HostIconSpec("anolis", "Anolis OS", Icons.Outlined.Terminal, Color(0xFF6B5BFF)),
        HostIconSpec("deepin", "Deepin", Icons.Outlined.Terminal, Color(0xFF2CA7F8)),
        HostIconSpec("kylin", "Kylin", Icons.Outlined.Terminal, Color(0xFFE91E63)),
        HostIconSpec("openeuler", "openEuler", Icons.Outlined.Terminal, Color(0xFF2B5EEA)),
        HostIconSpec("tencentos", "TencentOS", Icons.Outlined.Cloud, Color(0xFF0052D9)),
        HostIconSpec("uos", "UOS", Icons.Outlined.Terminal, Color(0xFF3468EB)),
        HostIconSpec("h3c", "H3C", Icons.Outlined.Router, Color(0xFFE60012)),
        HostIconSpec("huawei", "Huawei", Icons.Outlined.Cloud, Color(0xFFCF0A2C)),
        HostIconSpec("aws", "AWS", Icons.Outlined.Cloud, Color(0xFFFF9900)),
        HostIconSpec("k8s", "Kubernetes", Icons.Outlined.Cloud, Color(0xFF326CE5)),
        HostIconSpec("powershell", "PowerShell", Icons.Outlined.Terminal, Color(0xFF5391FE)),
        HostIconSpec("cmd", "Command Prompt", Icons.Outlined.Terminal, Color(0xFF6B7280)),
        HostIconSpec("git", "Git", Icons.Outlined.Code, Color(0xFFF05032)),
        HostIconSpec("docker", "Docker", Icons.Outlined.Cloud, Color(0xFF2496ED)),
        HostIconSpec("github", "GitHub", Icons.Outlined.Code, Color(0xFF6B7280)),
        HostIconSpec("gitlab", "GitLab", Icons.Outlined.Code, Color(0xFFFC6D26)),
        HostIconSpec("nginx", "Nginx", Icons.Outlined.Storage, Color(0xFF009639)),
        HostIconSpec("redis", "Redis", Icons.Outlined.Storage, Color(0xFFDC382D)),
        HostIconSpec("postgres", "PostgreSQL", Icons.Outlined.Storage, Color(0xFF4169E1)),
        HostIconSpec("mysql", "MySQL", Icons.Outlined.Storage, Color(0xFF4479A1)),
        HostIconSpec("mongodb", "MongoDB", Icons.Outlined.Storage, Color(0xFF47A248)),
        HostIconSpec("python", "Python", Icons.Outlined.Code, Color(0xFF3776AB)),
        HostIconSpec("js", "JavaScript", Icons.Outlined.Code, Color(0xFFF7DF1E)),
        HostIconSpec("ts", "TypeScript", Icons.Outlined.Code, Color(0xFF3178C6)),
        HostIconSpec("rust", "Rust", Icons.Outlined.Code, Color(0xFF6B7280)),
        HostIconSpec("go", "Go", Icons.Outlined.Code, Color(0xFF00ADD8)),
        HostIconSpec("node", "Node.js", Icons.Outlined.Code, Color(0xFF339933)),
        HostIconSpec("php", "PHP", Icons.Outlined.Code, Color(0xFF777BB4)),
        HostIconSpec("gcp", "Google Cloud", Icons.Outlined.Cloud, Color(0xFF4285F4)),
    )

    private val byKey = specs.associateBy(HostIconSpec::key)

    /**
     * Built-in connection icons exposed by the host editor.
     *
     * Keep this list aligned with the desktop client's picker semantics:
     * SERVER_ICONS + LINUX_ICONS + SYSTEM_ICONS. The registry intentionally
     * contains additional QUICK_ICONS keys so imported/synced connections can
     * still render them, but those service/language icons are not host-picker
     * choices.
     */
    private val pickerKeys = listOf(
        // SERVER_ICONS
        "server",
        "server-emerald",
        "server-amber",
        "server-rose",
        "server-violet",
        "server-cyan",
        "server-slate",
        // LINUX_ICONS
        "linux-default",
        "linux-emerald",
        "linux-amber",
        "linux-rose",
        "linux-violet",
        "linux-cyan",
        "linux-slate",
        // SYSTEM_ICONS
        "windows",
        "apple",
        "android",
        "linux",
        "ubuntu",
        "debian",
        "centos",
        "fedora",
        "arch",
        "manjaro",
        "opensuse",
        "rocky",
        "alma",
        "alpine",
        "kali",
        "mint",
        "nixos",
        "h3c",
        "k8s",
        "gentoo",
        "raspberrypi",
        "openwrt",
        "alibaba-cloud-linux",
        "anolis",
        "deepin",
        "kylin",
        "openeuler",
        "tencentos",
        "uos",
        "aws",
        "huawei",
        "git",
        "cmd",
        "powershell",
    )

    val pickerSpecs: List<HostIconSpec> = pickerKeys.map(byKey::getValue)

    fun normalizeKey(iconKey: String?): String? = HostIconKeyResolver.normalize(iconKey)

    fun resolve(iconKey: String?): HostIconSpec {
        val normalized = normalizeKey(iconKey)
        return normalized?.let(byKey::get) ?: byKey.getValue("server")
    }

    fun label(iconKey: String?): String = resolve(iconKey).label

    fun drawableRes(iconKey: String?): Int? {
        val normalized = normalizeKey(iconKey) ?: return null
        return drawableByKey[normalized] ?: if (normalized.startsWith("linux-")) drawableByKey["linux"] else null
    }

}

@Composable
internal fun HostIcon(
    iconKey: String?,
    modifier: Modifier = Modifier,
) {
    val spec = HostIconRegistry.resolve(iconKey)
    val drawableRes = HostIconRegistry.drawableRes(spec.key)
    if (drawableRes != null) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = null,
            modifier = modifier,
        )
    } else {
        Icon(
            imageVector = spec.imageVector,
            contentDescription = null,
            modifier = modifier,
            tint = spec.tint,
        )
    }
}

@Composable
internal fun HostIconPickerDialog(
    show: Boolean,
    selectedIconKey: String?,
    title: String,
    closeLabel: String,
    defaultLabel: String,
    onSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!show) return

    val selectedKey = HostIconRegistry.normalizeKey(selectedIconKey)
    NyaTermDialog(
        show = true,
        title = title,
        confirmLabel = closeLabel,
        dismissLabel = closeLabel,
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        showDismissButton = false,
    ) {
        NyaTermListItem(
            title = defaultLabel,
            leadingContent = {
                HostIcon(
                    iconKey = null,
                    modifier = Modifier.size(24.dp),
                )
            },
            onClick = { onSelected(null) },
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = HostIconRegistry.pickerSpecs,
                key = HostIconSpec::key,
            ) { spec ->
                val selected = spec.key == selectedKey
                Column(
                    modifier = Modifier
                        .border(
                            width = if (selected) 1.5.dp else 0.dp,
                            color = if (selected) spec.tint else Color.Transparent,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelected(spec.key) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HostIcon(
                        iconKey = spec.key,
                        modifier = Modifier.size(24.dp),
                    )
                    NyaTermText(
                        text = spec.label,
                        role = NyaTermTextRole.CAPTION,
                        modifier = Modifier.fillMaxWidth(),
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
