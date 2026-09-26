package com.nyakang.nyaterm.core.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostIconKeyResolverTest {
    @Test
    fun normalize_acceptsDesktopAliasesAndSvgSuffix() {
        assertEquals("arch", HostIconKeyResolver.normalize("ArchLinux.svg"))
        assertEquals("openwrt", HostIconKeyResolver.normalize("open_wrt"))
        assertEquals("powershell", HostIconKeyResolver.normalize("pwsh"))
        assertEquals("alibaba-cloud-linux", HostIconKeyResolver.normalize("AlibabaCloudLinux"))
    }

    @Test
    fun normalize_rejectsCustomDataUrlForPortableAndroidIcon() {
        assertNull(
            HostIconKeyResolver.normalize(
                "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB"
            )
        )
    }

    @Test
    fun inferFromRemoteSystem_matchesLinuxDistrosBeforeGenericLinux() {
        assertEquals(
            "ubuntu",
            HostIconKeyResolver.inferFromRemoteSystem(
                os = "PRETTY_NAME=\"Ubuntu 24.04 LTS\"\nID=ubuntu\nLinux",
                arch = "x86_64",
            ),
        )
        assertEquals(
            "openwrt",
            HostIconKeyResolver.inferFromRemoteSystem(
                os = "OpenWrt 23.05 Linux",
                arch = "aarch64",
            ),
        )
        assertEquals(
            "aws",
            HostIconKeyResolver.inferFromRemoteSystem(
                os = "Amazon Linux 2023",
                arch = "x86_64",
            ),
        )
    }

    @Test
    fun inferFromRemoteSystem_matchesGenericPlatforms() {
        assertEquals(
            "windows",
            HostIconKeyResolver.inferFromRemoteSystem(
                os = "Microsoft Windows [Version 10.0.26100]",
                arch = "AMD64",
            ),
        )
        assertEquals(
            "apple",
            HostIconKeyResolver.inferFromRemoteSystem(
                os = "Darwin",
                arch = "arm64",
            ),
        )
        assertEquals(
            "linux",
            HostIconKeyResolver.inferFromRemoteSystem(
                os = "Linux",
                arch = "x86_64",
            ),
        )
        assertNull(HostIconKeyResolver.inferFromRemoteSystem(os = "", arch = "x86_64"))
    }
}
