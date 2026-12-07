package com.localhf.chat.data.linux

import android.content.Context
import android.net.Uri
import android.os.Build
import android.system.Os
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

enum class RootfsMirror(val label: String, val subtitle: String, val url: String) {
    GITHUB(
        label = "GitHub Mirror",
        subtitle = "AntiGem Rootfs (~380 MB zip)",
        url = "https://github.com/Santoshkurmi/antigem/releases/download/rootfs-v2/bootrapz_2026-11-19.zip"
    ),
    HUGGING_FACE(
        label = "Hugging Face Mirror",
        subtitle = "santoshkurmi/rootfs-v2 dataset (~380 MB)",
        url = "https://huggingface.co/datasets/santoshkurmi/rootfs-v2/resolve/main/bootrapz_2026-11-19.zip"
    ),
    UBUNTU_BASE(
        label = "Ubuntu 24.04 Base",
        subtitle = "Official cdimage.ubuntu.com tar.gz (~30 MB)",
        url = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.1-base-arm64.tar.gz"
    )
}

sealed interface LinuxInstallState {
    data object Idle : LinuxInstallState
    data class Downloading(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : LinuxInstallState
    data class Extracting(val message: String, val filesProcessed: Int) : LinuxInstallState
    data class Installed(val fileCount: Int, val sizeLabel: String) : LinuxInstallState
    data class Error(val message: String) : LinuxInstallState
}

data class WorkspaceFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long
)

data class ShellExecResult(
    val exitCode: Int,
    val output: String,
    val durationMs: Long
)

class LinuxEnvironmentManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val homeDir: File = File(context.filesDir, "home").apply { mkdirs() }
    val projectsDir: File = File(homeDir, "projects").apply { mkdirs() }
    val linuxDir: File = File(context.filesDir, "linux").apply { mkdirs() }
    val rootfsDir: File = File(linuxDir, "rootfs").apply { mkdirs() }
    val downloadsDir: File = File(linuxDir, "downloads").apply { mkdirs() }
    val tmpDir: File = File(linuxDir, "tmp").apply { mkdirs() }

    private val _installState = MutableStateFlow<LinuxInstallState>(LinuxInstallState.Idle)
    val installState: StateFlow<LinuxInstallState> = _installState.asStateFlow()

    private val _installLogs = MutableStateFlow<List<String>>(emptyList())
    val installLogs: StateFlow<List<String>> = _installLogs.asStateFlow()

    private val _terminalOutput = MutableStateFlow(
        "PocketHF Built-in Shell & Linux Environment Ready.\n" +
            "Workspace: ${projectsDir.absolutePath}\n" +
            "Type a command below or install a Linux Rootfs from GitHub / Hugging Face.\n"
    )
    val terminalOutput: StateFlow<String> = _terminalOutput.asStateFlow()

    private val _isCommandRunning = MutableStateFlow(false)
    val isCommandRunning: StateFlow<Boolean> = _isCommandRunning.asStateFlow()

    @Volatile
    private var activeProcess: Process? = null
    private var installJob: Job? = null

    init {
        refreshInstallState()
    }

    fun isRootfsInstalled(): Boolean {
        val usrBin = File(rootfsDir, "usr/bin")
        val bin = File(rootfsDir, "bin")
        return (usrBin.exists() && (usrBin.listFiles()?.isNotEmpty() == true)) ||
            (bin.exists() && (bin.listFiles()?.isNotEmpty() == true))
    }

    fun refreshInstallState() {
        if (isRootfsInstalled()) {
            ensureRootfsExecutableAndSymlinks()
            val count = (File(rootfsDir, "usr/bin").listFiles()?.size ?: 0) +
                (File(rootfsDir, "bin").listFiles()?.size ?: 0)
            val mb = dirSizeBytes(rootfsDir) / (1024 * 1024)
            _installState.value = LinuxInstallState.Installed(count, "${mb} MB")
        } else if (_installState.value is LinuxInstallState.Installed) {
            _installState.value = LinuxInstallState.Idle
        }
    }

    private fun ensureRootfsExecutableAndSymlinks() {
        listOf(
            File(rootfsDir, "usr/bin"),
            File(rootfsDir, "usr/bin/applets"),
            File(rootfsDir, "usr/libexec"),
            File(rootfsDir, "bin"),
            File(homeDir, ".local/bin"),
            File(homeDir, ".opencode/bin")
        ).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (f.isFile && !f.canExecute()) f.setExecutable(true, false)
            }
        }
        listOf(File(rootfsDir, "SYMLINKS.txt"), File(rootfsDir, "usr/SYMLINKS.txt")).forEach { symFile ->
            if (symFile.isFile) {
                val baseDir = symFile.parentFile ?: rootfsDir
                runCatching {
                    symFile.readLines().forEach { line ->
                        val parts = line.split("←")
                        if (parts.size == 2) {
                            val target = parts[0].trim()
                            val linkRel = parts[1].trim().removePrefix("./")
                            val linkFile = File(baseDir, linkRel)
                            if (!linkFile.exists()) {
                                linkFile.parentFile?.mkdirs()
                                runCatching { Os.symlink(target, linkFile.absolutePath) }
                            }
                        }
                    }
                }
            }
        }
        repairBrokenRootfsSymlinks()
    }

    /**
     * Repairs ZIP-extracted POSIX symlinks that were previously written as tiny plain-text
     * target-path files (e.g. `libreadline.so.8` containing `"libreadline.so.8.2"`).
     */
    private fun repairBrokenRootfsSymlinks() {
        val dirsToRepair = listOf(
            File(rootfsDir, "usr/lib"),
            File(rootfsDir, "lib"),
            File(rootfsDir, "usr/bin"),
            File(rootfsDir, "usr/bin/applets"),
            File(rootfsDir, "bin"),
            File(rootfsDir, "usr/libexec")
        )
        dirsToRepair.forEach { dir ->
            if (!dir.isDirectory) return@forEach
            dir.listFiles()?.forEach { f ->
                val len = f.length()
                if (f.isFile && len in 1L..240L) {
                    val isAlreadySymlink = runCatching {
                        Os.lstat(f.absolutePath).st_mode and 0xF000 == 0xA000
                    }.getOrDefault(false)
                    if (!isAlreadySymlink) {
                        val content = runCatching { f.readText(Charsets.UTF_8).trim() }.getOrNull()
                        if (!content.isNullOrBlank() &&
                            !content.contains('\n') &&
                            !content.contains('\u0000') &&
                            !content.startsWith("#!")
                        ) {
                            val resolvedTarget = File(dir, content)
                            if (resolvedTarget.exists() || content.contains(".so") || content.startsWith("../")) {
                                runCatching {
                                    f.delete()
                                    Os.symlink(content, f.absolutePath)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun logInstall(msg: String) {
        _installLogs.value = (_installLogs.value + msg).takeLast(200)
    }

    fun installFromUrl(url: String, mirrorName: String = "Mirror") {
        if (installJob?.isActive == true) return
        val resolvedUrl = resolveAbiUrl(url)
        installJob = scope.launch {
            try {
                _installLogs.value = emptyList()
                logInstall("Starting download from $mirrorName: $resolvedUrl")
                _installState.value = LinuxInstallState.Downloading(0, 0L, -1L)

                val fileName = resolvedUrl.substringAfterLast('/').substringBefore('?')
                    .ifBlank { "rootfs_archive.zip" }
                val archiveFile = File(downloadsDir, fileName)

                val request = Request.Builder().url(resolvedUrl).build()
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Download failed: HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty download body")
                    val total = body.contentLength()
                    var downloaded = 0L
                    var lastReport = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(archiveFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReport > 250L) {
                                    val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else -1
                                    _installState.value = LinuxInstallState.Downloading(pct, downloaded, total)
                                    lastReport = now
                                }
                            }
                        }
                    }
                }

                logInstall("Downloaded ${archiveFile.name} (${archiveFile.length() / (1024 * 1024)} MB). Extracting…")
                extractArchive(archiveFile)
                archiveFile.delete()
                refreshInstallState()
                logInstall("Linux environment ready in ${rootfsDir.absolutePath}")
            } catch (e: CancellationException) {
                logInstall("Installation cancelled.")
                _installState.value = LinuxInstallState.Idle
            } catch (t: Throwable) {
                logInstall("ERROR: ${t.message}")
                _installState.value = LinuxInstallState.Error(t.message ?: "Linux install failed")
            }
        }
    }

    fun installFromLocalUri(uri: Uri) {
        if (installJob?.isActive == true) return
        installJob = scope.launch {
            try {
                _installLogs.value = emptyList()
                logInstall("Copying local rootfs archive…")
                _installState.value = LinuxInstallState.Extracting("Copying archive…", 0)
                val dest = File(downloadsDir, "local_rootfs_${System.currentTimeMillis()}.zip")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Unable to read selected file")
                extractArchive(dest)
                dest.delete()
                refreshInstallState()
                logInstall("Local archive installed!")
            } catch (t: Throwable) {
                logInstall("ERROR: ${t.message}")
                _installState.value = LinuxInstallState.Error(t.message ?: "Failed to import archive")
            }
        }
    }

    fun cancelInstall() {
        installJob?.cancel()
        _installState.value = LinuxInstallState.Idle
    }

    fun clearRootfs() {
        scope.launch {
            rootfsDir.deleteRecursively()
            rootfsDir.mkdirs()
            _installState.value = LinuxInstallState.Idle
            logInstall("Removed Linux rootfs directory.")
        }
    }

    private fun extractArchive(archiveFile: File) {
        rootfsDir.mkdirs()
        val nameLower = archiveFile.name.lowercase()
        if (nameLower.endsWith(".tar.gz") || nameLower.endsWith(".tgz") || nameLower.endsWith(".tar.xz")) {
            _installState.value = LinuxInstallState.Extracting("Unpacking tarball with tar…", 0)
            val pb = ProcessBuilder("tar", "-xf", archiveFile.absolutePath, "-C", rootfsDir.absolutePath)
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            if (code != 0) {
                throw IllegalStateException("tar exited with $code: $out")
            }
            return
        }

        // ZIP extraction preserving POSIX S_IFLNK symlinks & Unix permissions (matching AntiGem)
        val unixModes = readZipUnixModes(archiveFile)
        var count = 0
        ZipFile(archiveFile).use { zip ->
            val buffer = ByteArray(32 * 1024)
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val rawName = entry.name
                val cleanName = rawName.trimStart('/')
                if (cleanName.isNotEmpty() && !cleanName.contains("..")) {
                    val outFile = File(rootfsDir, cleanName)
                    val unixMode = unixModes[rawName] ?: 0
                    if ((unixMode and 0xF000) == 0xA000) {
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists()) outFile.delete()
                        val symlinkTarget = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                        if (symlinkTarget.isNotBlank()) {
                            runCatching { Os.symlink(symlinkTarget, outFile.absolutePath) }
                        }
                    } else if (entry.isDirectory) {
                        outFile.mkdirs()
                        if (unixMode != 0) runCatching { Os.chmod(outFile.absolutePath, unixMode and 0x1FF) }
                    } else {
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists()) outFile.delete()
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(outFile).use { fos ->
                                var len: Int
                                while (input.read(buffer).also { len = it } > 0) {
                                    fos.write(buffer, 0, len)
                                }
                            }
                        }
                        if (unixMode != 0) {
                            runCatching { Os.chmod(outFile.absolutePath, unixMode and 0x1FF) }
                        } else if (cleanName.contains("/bin/") || cleanName.startsWith("bin/") || cleanName.endsWith(".sh")) {
                            outFile.setExecutable(true, false)
                        }
                    }
                    count++
                    if (count % 150 == 0) {
                        _installState.value = LinuxInstallState.Extracting("Extracting rootfs…", count)
                    }
                }
            }
        }
    }

    private fun readZipUnixModes(file: File): Map<String, Int> = try {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            val tailLen = minOf(len, 22L + 65535L).toInt()
            val tail = ByteArray(tailLen)
            raf.seek(len - tailLen)
            raf.readFully(tail)
            val t = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
            val eocd = (tailLen - 22 downTo 0).firstOrNull { t.getInt(it) == 0x06054b50 }
                ?: return@use emptyMap()
            val cdSize = t.getInt(eocd + 12).toLong() and 0xFFFFFFFFL
            val cdOffset = t.getInt(eocd + 16).toLong() and 0xFFFFFFFFL
            if (cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL || cdOffset + cdSize > len) return@use emptyMap()
            val cd = ByteArray(cdSize.toInt())
            raf.seek(cdOffset)
            raf.readFully(cd)
            val c = ByteBuffer.wrap(cd).order(ByteOrder.LITTLE_ENDIAN)
            val modes = HashMap<String, Int>()
            var p = 0
            while (p + 46 <= cd.size && c.getInt(p) == 0x02014b50) {
                val madeBy = c.getShort(p + 4).toInt() and 0xFFFF
                val nameLen = c.getShort(p + 28).toInt() and 0xFFFF
                val extraLen = c.getShort(p + 30).toInt() and 0xFFFF
                val commentLen = c.getShort(p + 32).toInt() and 0xFFFF
                val externalAttrs = c.getInt(p + 38)
                if (p + 46 + nameLen > cd.size) break
                if (madeBy shr 8 == 3) {
                    modes[String(cd, p + 46, nameLen, Charsets.UTF_8)] = (externalAttrs ushr 16) and 0xFFFF
                }
                p += 46 + nameLen + extraLen + commentLen
            }
            modes
        }
    } catch (_: Exception) {
        emptyMap()
    }

    private fun resolveAbiUrl(url: String): String {
        val isX86 = Build.SUPPORTED_ABIS.firstOrNull()?.contains("x86_64") == true
        return if (isX86 && url.contains("bootrapz_2026-11-19.zip")) {
            "https://github.com/Santoshkurmi/antigem/releases/download/rootfs-v2/bootrapz_x86_64_2026-11-20.zip"
        } else if (isX86 && url.contains("ubuntu-base") && url.contains("arm64")) {
            url.replace("arm64", "amd64")
        } else {
            url
        }
    }

    fun appendTerminalText(text: String) {
        val combined = _terminalOutput.value + text
        _terminalOutput.value = if (combined.length > 24_000) combined.takeLast(20_000) else combined
    }

    fun clearTerminal() {
        _terminalOutput.value = ""
    }

    fun stopRunningCommand() {
        activeProcess?.destroyForcibly()
        activeProcess = null
        _isCommandRunning.value = false
    }

    suspend fun runShellCommand(
        command: String,
        workDir: File = projectsDir,
        timeoutSeconds: Long = 30L,
        appendToConsole: Boolean = true
    ): ShellExecResult = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return@withContext ShellExecResult(0, "", 0L)
        if (trimmed == "clear" && appendToConsole) {
            clearTerminal()
            return@withContext ShellExecResult(0, "", 0L)
        }

        _isCommandRunning.value = true
        val start = System.currentTimeMillis()
        if (appendToConsole) {
            appendTerminalText("\n$ $trimmed\n")
        }
        val sb = StringBuilder()

        try {
            val envPath = buildList {
                add(File(homeDir, ".opencode/bin").apply { mkdirs() }.absolutePath)
                add(File(homeDir, ".local/bin").apply { mkdirs() }.absolutePath)
                add(File(homeDir, ".npm-global/bin").apply { mkdirs() }.absolutePath)
                listOf(
                    File(rootfsDir, "home/.local/bin"),
                    File(rootfsDir, "usr/bin"),
                    File(rootfsDir, "usr/bin/applets"),
                    File(rootfsDir, "usr/local/bin"),
                    File(rootfsDir, "bin")
                ).forEach { dir -> if (dir.exists()) add(dir.absolutePath) }
                add("/system/bin")
                add("/system/xbin")
                add("/vendor/bin")
            }.joinToString(":")

            val ldLibPath = listOf(
                File(rootfsDir, "usr/lib"),
                File(rootfsDir, "lib")
            ).filter { it.exists() }.joinToString(":") { it.absolutePath }

            val shellBin = listOf(
                File(rootfsDir, "usr/bin/bash").absolutePath,
                File(rootfsDir, "usr/bin/sh").absolutePath,
                File(rootfsDir, "bin/bash").absolutePath,
                File(rootfsDir, "bin/sh").absolutePath,
                "/system/bin/sh",
                "sh"
            ).firstOrNull { it == "sh" || (File(it).exists() && File(it).canExecute()) } ?: "/system/bin/sh"

            val pb = ProcessBuilder(shellBin, "-c", trimmed)
            pb.directory(workDir.apply { mkdirs() })
            pb.redirectErrorStream(true)
            pb.environment().apply {
                put("HOME", homeDir.absolutePath)
                put("TMPDIR", tmpDir.absolutePath)
                put("PATH", envPath)
                put("PREFIX", File(rootfsDir, "usr").absolutePath)
                put("NPM_CONFIG_PREFIX", File(homeDir, ".npm-global").absolutePath)
                put("LANG", "en_US.UTF-8")
                put("TERM", "xterm-256color")
                if (ldLibPath.isNotBlank()) put("LD_LIBRARY_PATH", ldLibPath)
                val certPem = File(rootfsDir, "usr/etc/tls/cert.pem")
                if (certPem.isFile) {
                    put("SSL_CERT_FILE", certPem.absolutePath)
                    put("NODE_EXTRA_CA_CERTS", certPem.absolutePath)
                }
            }

            val proc = pb.start()
            activeProcess = proc

            val reader = BufferedReader(InputStreamReader(proc.inputStream))
            val readJob = scope.launch {
                try {
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val l = line ?: break
                        sb.appendLine(l)
                        if (appendToConsole) appendTerminalText("$l\n")
                    }
                } catch (_: Throwable) {
                }
            }

            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                val msg = "\n[Command timed out after ${timeoutSeconds}s]\n"
                sb.append(msg)
                if (appendToConsole) appendTerminalText(msg)
            }
            readJob.join()
            val exit = if (finished) proc.exitValue() else -1
            if (appendToConsole && exit != 0) {
                appendTerminalText("[exit $exit]\n")
            }
            ShellExecResult(exit, sb.toString().trimEnd(), System.currentTimeMillis() - start)
        } catch (t: Throwable) {
            val err = "Shell error: ${t.message}"
            if (appendToConsole) appendTerminalText("$err\n")
            ShellExecResult(-1, err, System.currentTimeMillis() - start)
        } finally {
            activeProcess = null
            _isCommandRunning.value = false
        }
    }

    fun listWorkspaceFiles(dir: File = projectsDir): List<WorkspaceFileEntry> {
        dir.mkdirs()
        return (dir.listFiles() ?: emptyArray())
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .map { f ->
                WorkspaceFileEntry(
                    name = f.name,
                    path = f.absolutePath,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isDirectory) 0L else f.length(),
                    lastModified = f.lastModified()
                )
            }
    }

    fun readWorkspaceFile(path: String, maxChars: Int = 32_000): String {
        val f = resolveSafePath(path)
        if (!f.exists() || !f.isFile) throw IllegalArgumentException("File not found: $path")
        val content = f.readText()
        return if (content.length > maxChars) content.take(maxChars) + "\n… [truncated]" else content
    }

    fun writeWorkspaceFile(path: String, content: String): File {
        val f = resolveSafePath(path)
        f.parentFile?.mkdirs()
        f.writeText(content)
        return f
    }

    fun createWorkspaceDirectory(parentDir: File, name: String): File {
        val clean = name.trim().replace("/", "_")
        val target = File(parentDir, clean)
        target.mkdirs()
        return target
    }

    fun deleteWorkspaceEntry(path: String): Boolean {
        val f = resolveSafePath(path)
        return f.deleteRecursively()
    }

    fun resolveSafePath(path: String): File {
        val candidate = if (path.startsWith("/")) File(path) else File(projectsDir, path)
        val canonical = candidate.canonicalFile
        val base1 = homeDir.canonicalFile
        val base2 = linuxDir.canonicalFile
        if (!canonical.path.startsWith(base1.path) && !canonical.path.startsWith(base2.path)) {
            throw SecurityException("Path outside PocketHF workspace: $path")
        }
        return canonical
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L
    }
}
