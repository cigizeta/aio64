package io.github.cigizeta.aio64

import io.github.cigizeta.aio64.toast.APP_ID
import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * The background checks, as Alfiere's: a per-user Task Scheduler task running `Aio64.exe --check`
 * every 15 minutes, the phone's pace (MovesWorker). schtasks.exe is started directly, never
 * through a shell, and needs no admin rights for a task of the current user. The task is named
 * after Aio64's reverse-domain identity, so no other program's task can share its name, and the
 * release and the dev build each have their own; it sits at the top level, since schtasks can
 * create a task folder but cannot delete one.
 */
object ScheduledTask {
    private val TASK = APP_ID

    /**
     * Creates the task, or replaces it (`/F`) so it points at [exe] even if the folder moved, and
     * runs with the current settings even if an older Aio64 created it differently.
     *
     * From an XML definition, since schtasks' flags cannot change Task Scheduler's defaults,
     * which skip every check on battery power and never catch up one missed while the PC slept.
     * Here the task runs on battery, catches up at wake-up, but never wakes the PC itself. A
     * stuck check is stopped after 5 minutes, and a start while one still runs is skipped.
     */
    fun ensure(exe: String): String? {
        val file = try {
            File.createTempFile("aio64-task", ".xml").apply {
                // UTF-16 little-endian with its byte order mark, as schtasks expects.
                writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + taskXml(exe).toByteArray(Charsets.UTF_16LE))
            }
        } catch (e: Exception) {
            return e.message ?: "cannot write the task definition"
        }
        return try {
            schtasks("/Create", "/F", "/TN", TASK, "/XML", file.absolutePath)
        } finally {
            file.delete()
        }
    }

    private fun taskXml(exe: String): String {
        val start = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)
        return """<?xml version="1.0" encoding="UTF-16"?>
<Task version="1.2" xmlns="http://schemas.microsoft.com/windows/2004/02/mit/task">
  <Triggers>
    <TimeTrigger>
      <StartBoundary>$start</StartBoundary>
      <Repetition><Interval>PT15M</Interval></Repetition>
      <Enabled>true</Enabled>
    </TimeTrigger>
  </Triggers>
  <Principals>
    <Principal id="Author">
      <LogonType>InteractiveToken</LogonType>
      <RunLevel>LeastPrivilege</RunLevel>
    </Principal>
  </Principals>
  <Settings>
    <MultipleInstancesPolicy>IgnoreNew</MultipleInstancesPolicy>
    <DisallowStartIfOnBatteries>false</DisallowStartIfOnBatteries>
    <StopIfGoingOnBatteries>false</StopIfGoingOnBatteries>
    <StartWhenAvailable>true</StartWhenAvailable>
    <WakeToRun>false</WakeToRun>
    <ExecutionTimeLimit>PT5M</ExecutionTimeLimit>
    <Enabled>true</Enabled>
  </Settings>
  <Actions Context="Author">
    <Exec>
      <Command>${escape(exe)}</Command>
      <Arguments>--check</Arguments>
    </Exec>
  </Actions>
</Task>
"""
    }

    private fun escape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** Deletes the task; no error if it does not exist. */
    fun delete(): String? =
        if (schtasks("/Query", "/TN", TASK) != null) null else schtasks("/Delete", "/F", "/TN", TASK)

    /** Returns an error message, or null on success. */
    private fun schtasks(vararg args: String): String? =
        try {
            val process = ProcessBuilder(listOf("schtasks.exe") + args).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            when {
                !process.waitFor(30, TimeUnit.SECONDS) -> {
                    process.destroy()
                    "schtasks timed out"
                }
                process.exitValue() != 0 -> "schtasks failed (${process.exitValue()}): ${output.trim()}"
                else -> null
            }
        } catch (e: Exception) {
            e.message ?: "cannot start schtasks.exe"
        }
}
