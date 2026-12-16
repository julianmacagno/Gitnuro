package com.jetpackduba.gitnuro

import com.jetpackduba.gitnuro.common.AppConstants

import java.io.IOException
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.div
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText

object Installer {
    private val osName = System.getProperty("os.name").lowercase()
    private val isWindows = osName.contains("win")
    private val isMac = osName.contains("mac")
    private val home = Path.of(System.getProperty("user.home"))
    private val javaBin = Path.of(System.getProperty("java.home")) / "bin" / if (isWindows) "javaw.exe" else "java"

    /**
     * Memory-saving JVM flags for the launchers (measured with BenchScenario, see DEVELOPMENT.md):
     * a small serial GC instead of G1 (its structures are sized for the max heap), a heap that shrinks, C1 only (C2's
     * compiler arenas cost ~50 MB) and, on Linux, a periodic glibc malloc_trim (freed native memory, mostly Skia's, is
     * otherwise never returned to the OS, ~30 MB).
     * ponytail: C1 only is slower in hot loops (big diffs), use GITIA_JAVA_OPTS="-XX:TieredStopAtLevel=4" to undo it.
     */
    private val isLinux = !isWindows && !isMac
    private val jvmFlags = listOfNotNull(
        "-XX:+UseSerialGC", "-Xms16m", "-Xmx2g", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=25",
        "-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=48m",
        "-XX:TrimNativeHeapInterval=30000".takeIf { isLinux },
    ).joinToString(" ")

    /**
     * The Linux and macOS launchers append GITIA_JAVA_OPTS to [jvmFlags]; a Windows shortcut can't read environment
     * variables, so there the app starts itself once more with them. Returns true when this process must exit.
     * ponytail: costs a second JVM startup, only when the variable is set.
     */
    fun relaunchWithJavaOpts(args: Array<String>): Boolean {
        val opts = System.getenv("GITIA_JAVA_OPTS")?.trim().orEmpty()
        if (!isWindows || opts.isEmpty() || System.getProperty("gitia.javaOpts") != null) return false

        val java = ProcessHandle.current().info().command().orElse(null) ?: return false
        val jar = runCatching { currentJar() }.getOrNull() ?: return false // not started from the jar (e.g. gradle)

        ProcessBuilder(
            listOf(java) + ManagementFactory.getRuntimeMXBean().inputArguments + opts.split(Regex("\\s+")) +
                "-Dgitia.javaOpts=applied" + "-jar" + jar.toString() + args
        ).inheritIO().start()

        return true
    }

    /**
     * Windows can't replace a jar that a running JVM has open, and the copy only retries for a minute, so the installer
     * waits for this app to exit (however long that takes) and installs then.
     */
    fun spawnInstallFrom(jar: Path): Process {
        val command = mutableListOf(javaBin.toString(), "-jar", jar.toString(), "--install")
        val builder = ProcessBuilder(command)

        if (isWindows) {
            command += listOf(AFTER_EXIT_ARG, ProcessHandle.current().pid().toString())
            // javaw has no console to inherit: a log next to the jar is the only trace if the install fails
            builder.redirectErrorStream(true).redirectOutput(jar.resolveSibling("install.log").toFile())
        } else {
            builder.inheritIO()
        }

        return builder.start()
    }

    /**
     * Opens the installed app, installed from an update jar by [installer]; the caller exits right after.
     * On Windows a pending install waits for the app to exit, and the app can't start before it has replaced the jar,
     * so a marker next to [updateJar] makes that installer launch the app when it is done. If the installer is no
     * longer running (it failed) there is nobody to read the marker, so the app is launched right away.
     */
    fun restartInstalled(updateJar: Path, installer: Process) {
        if (isWindows && installer.isAlive) updateJar.resolveSibling(RESTART_MARKER).createFile() else launchInstalled()
    }

    private fun launchInstalled() {
        val command = when {
            isWindows -> listOf("cmd", "/c", "start", "", windowsShortcut().toString())
            isMac -> listOf("open", "-n", (home / "Applications/GitIA.app").toString())
            else -> listOf((home / ".local/bin/gitia").toString())
        }

        ProcessBuilder(command).inheritIO().start()
    }

    fun run(argList: Array<String>): Boolean {
        val install = "--install" in argList
        val uninstall = "--uninstall" in argList

        if (!install && !uninstall) return false

        val afterExit = argList.getOrNull(argList.indexOf(AFTER_EXIT_ARG) + 1)?.toLongOrNull()
        afterExit?.let { pid -> ProcessHandle.of(pid).ifPresent { it.onExit().join() } }

        when {
            isWindows -> if (install) installWindows() else uninstallWindows()
            isMac -> if (install) installMac() else uninstallMac()
            else -> if (install) installLinux() else uninstallLinux()
        }

        println(if (install) "${AppConstants.APP_NAME} installed" else "${AppConstants.APP_NAME} uninstalled")

        // the app asked to restart while this install was waiting for it to exit
        if (afterExit != null && currentJar().resolveSibling(RESTART_MARKER).exists()) launchInstalled()
        return true
    }

    private fun installLinux() {
        val dir = home / ".local/share/gitia"
        val jar = dir / "gitia.jar"
        val icon = dir / "icon.png"
        val launcher = home / ".local/bin/gitia"
        val desktopFile = home / ".local/share/applications/gitia.desktop"

        copyJar(jar)
        copyResource("icon.png", icon)

        writeFile(
            launcher,
            "#!/bin/sh\nexport MALLOC_ARENA_MAX=2\nexec \"$javaBin\" $jvmFlags \$GITIA_JAVA_OPTS -jar \"$jar\" \"\$@\"\n",
            "rwxr-xr-x",
        )
        writeFile(
            desktopFile,
            """
            [Desktop Entry]
            Name=${AppConstants.APP_NAME}
            Comment=An enhanced, AI-developed fork of Gitnuro
            Exec="$launcher"
            Icon=$icon
            Terminal=false
            Type=Application
            Categories=Development;
            StartupWMClass=gitia
            """.trimIndent() + "\n",
            "rw-r--r--",
        )
    }

    private fun uninstallLinux() {
        (home / ".local/bin/gitia").deleteIfExists()
        (home / ".local/share/applications/gitia.desktop").deleteIfExists()
        (home / ".local/share/gitia").toFile().deleteRecursively()
    }

    private fun installMac() {
        val app = home / "Applications/GitIA.app"
        val resourcesDir = app / "Contents/Resources"
        val executable = app / "Contents/MacOS/GitIA"

        copyJar(resourcesDir / "gitia.jar")
        copyResource("icon.icns", resourcesDir / "icon.icns")

        writeFile(
            executable,
            "#!/bin/sh\n" +
                "DIR=\"\$(cd \"\$(dirname \"\$0\")/../Resources\" && pwd)\"\n" +
                "exec \"$javaBin\" $jvmFlags \$GITIA_JAVA_OPTS -Dapple.awt.application.appearance=system -Xdock:name=GitIA " +
                "-jar \"\$DIR/gitia.jar\" \"\$@\"\n",
            "rwxr-xr-x",
        )
        writeFile(
            app / "Contents/Info.plist",
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0">
            <dict>
                <key>CFBundleName</key><string>${AppConstants.APP_NAME}</string>
                <key>CFBundleDisplayName</key><string>${AppConstants.APP_NAME}</string>
                <key>CFBundleIdentifier</key><string>io.github.julianmacagno.gitia</string>
                <key>CFBundleExecutable</key><string>GitIA</string>
                <key>CFBundleIconFile</key><string>icon</string>
                <key>CFBundlePackageType</key><string>APPL</string>
                <key>CFBundleVersion</key><string>${AppConstants.APP_VERSION}</string>
                <key>CFBundleShortVersionString</key><string>${AppConstants.APP_VERSION}</string>
                <key>NSHighResolutionCapable</key><true/>
            </dict>
            </plist>
            """.trimIndent() + "\n",
            "rw-r--r--",
        )
    }

    private fun uninstallMac() {
        (home / "Applications/GitIA.app").toFile().deleteRecursively()
    }

    private fun installWindows() {
        val dir = Path.of(System.getenv("LOCALAPPDATA")) / "GitIA"
        val jar = dir / "gitia.jar"
        val icon = dir / "icon.ico"

        copyJar(jar)
        copyResource("icon.ico", icon)

        // Values travel as environment variables: Java doesn't escape quotes in Windows command lines, so paths and
        // the quoted jar in Arguments would be mangled if they were part of the -Command text.
        exec(
            "powershell", "-NoProfile", "-Command",
            "\$s = (New-Object -ComObject WScript.Shell).CreateShortcut(\$env:GITIA_LNK); " +
                "\$s.TargetPath = \$env:GITIA_JAVA; " +
                "\$s.Arguments = \$env:GITIA_ARGS; " +
                "\$s.IconLocation = \$env:GITIA_ICON + ',0'; " +
                "\$s.Save()",
            env = mapOf(
                "GITIA_LNK" to windowsShortcut().toString(),
                "GITIA_JAVA" to javaBin.toString(),
                "GITIA_ARGS" to "$jvmFlags -jar \"$jar\"",
                "GITIA_ICON" to icon.toString(),
            ),
        )

        mapOf(
            "DisplayName" to AppConstants.APP_NAME,
            "DisplayVersion" to AppConstants.APP_VERSION,
            "DisplayIcon" to icon.toString(),
            "UninstallString" to "\"$javaBin\" -jar \"$jar\" --uninstall",
        ).forEach { (name, value) ->
            // reg.exe needs the embedded quotes of UninstallString escaped, Java leaves them as they are
            exec("reg", "add", WINDOWS_UNINSTALL_KEY, "/v", name, "/d", value.replace("\"", "\\\""), "/f")
        }
    }

    private fun uninstallWindows() {
        val dir = Path.of(System.getenv("LOCALAPPDATA")) / "GitIA"

        windowsShortcut().deleteIfExists()
        exec("reg", "delete", WINDOWS_UNINSTALL_KEY, "/f")
        ProcessBuilder("cmd", "/c", "ping -n 3 127.0.0.1 >nul & rmdir /s /q \"$dir\"").start()
    }

    private fun windowsShortcut(): Path =
        Path.of(System.getenv("APPDATA")) / "Microsoft/Windows/Start Menu/Programs/GitIA.lnk"

    private fun currentJar(): Path {
        val jar = Path.of(Installer::class.java.protectionDomain.codeSource.location.toURI())

        require(jar.isRegularFile() && jar.extension == "jar") {
            "Run the installer from the GitIA jar: java -jar GitIA-universal.jar --install"
        }

        return jar
    }

    private fun copyJar(target: Path) {
        val source = currentJar()

        if (target.exists() && Files.isSameFile(source, target)) return

        val temp = target.resolveSibling("${target.fileName}.new")
        target.parent.createDirectories()
        Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING)
        var attempt = 0
        while (true) {
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
                return
            } catch (e: IOException) {
                if (!isWindows || ++attempt >= WINDOWS_MAX_MOVE_ATTEMPTS) throw e
                Thread.sleep(500)
            }
        }
    }

    private fun copyResource(name: String, target: Path) {
        target.parent.createDirectories()

        Installer::class.java.getResourceAsStream("/installer/$name")!!.use {
            Files.copy(it, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun writeFile(target: Path, content: String, permission: String) {
        target.parent.createDirectories()
        target.writeText(content)
        target.setPosixFilePermissions(PosixFilePermissions.fromString(permission))
    }

    private fun exec(vararg command: String, env: Map<String, String> = emptyMap()) {
        val builder = ProcessBuilder(*command).inheritIO()
        builder.environment().putAll(env)
        val exitCode = builder.start().waitFor()

        check(exitCode == 0) { "${command.first()} failed with exit code $exitCode" }
    }

    // 0.5 s each: up to an hour, in case another GitIA window keeps the jar open after this one exited
    private const val WINDOWS_MAX_MOVE_ATTEMPTS = 7200
    private const val AFTER_EXIT_ARG = "--after-exit"
    private const val RESTART_MARKER = "restart"
    private const val WINDOWS_UNINSTALL_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\GitIA"
}
