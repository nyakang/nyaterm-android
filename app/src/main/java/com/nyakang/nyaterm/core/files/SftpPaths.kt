package com.nyakang.nyaterm.core.files

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.SftpException

/** Only use with JSch APIs that unquote/glob paths (mkdir and realpath use literal paths). */
internal fun RemotePath.sftpLiteral(): String = buildString {
    for (character in value) {
        if (character == '\\' || character == '*' || character == '?') append('\\')
        append(character)
    }
}

internal fun ChannelSftp.requireMissing(path: RemotePath) {
    try {
        lstat(path.sftpLiteral())
    } catch (error: SftpException) {
        if (error.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return
        throw error
    }
    throw IllegalArgumentException("Remote path already exists: ${path.value}")
}

/** Must be called under the connection's directory-operation lock. */
internal fun ChannelSftp.publishNewFile(temporary: RemotePath, destination: RemotePath) {
    requireMissing(destination)
    when {
        getExtension("hardlink@openssh.com") == "1" ->
            hardlink(temporary.sftpLiteral(), destination.sftpLiteral())
        getExtension("posix-rename@openssh.com") != "1" ->
            // Standard SFTP v3 RENAME must fail if the destination already exists.
            rename(temporary.sftpLiteral(), destination.sftpLiteral())
        else -> error("This server cannot safely publish a file without overwriting an existing file")
    }
}
