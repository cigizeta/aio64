package io.github.cigizeta.mentes.acpspike

import com.agentclientprotocol.client.Client
import com.agentclientprotocol.client.ClientInfo
import com.agentclientprotocol.common.ClientSessionOperations
import com.agentclientprotocol.common.Event
import com.agentclientprotocol.common.SessionCreationParameters
import com.agentclientprotocol.model.ContentBlock
import com.agentclientprotocol.model.Implementation
import com.agentclientprotocol.model.PermissionOption
import com.agentclientprotocol.model.PermissionOptionKind
import com.agentclientprotocol.model.RequestPermissionOutcome
import com.agentclientprotocol.model.RequestPermissionResponse
import com.agentclientprotocol.model.SessionUpdate
import com.agentclientprotocol.protocol.Protocol
import com.agentclientprotocol.transport.StdioTransport
import java.io.IOException
import java.nio.file.Files
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement

// Pinned rather than the moving @preview tag, so reruns test the same adapter.
private val ADAPTER_COMMAND = listOf("npx", "@agentclientprotocol/claude-agent-acp@0.85.2-preview.19")

fun main() {
    val process = try {
        // npx is resolved through PATH: on Volta setups it is a shim that
        // exists only on the PATH set up by the shell profile.
        ProcessBuilder(ADAPTER_COMMAND).start()
    } catch (e: IOException) {
        System.err.println("Cannot start ${ADAPTER_COMMAND.joinToString(" ")}: ${e.message}")
        System.err.println("PATH seen by this process: ${System.getenv("PATH")}")
        exitProcess(1)
    }

    Thread { process.errorStream.copyTo(System.err) }.apply {
        isDaemon = true
        start()
    }

    // The protocol runs in its own scope so that it can be cancelled at the
    // end; otherwise its reader coroutine would keep runBlocking alive.
    val acpScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val exitCode = runBlocking {
        try {
            hello(acpScope, process)
            0
        } catch (e: Throwable) {
            // Authentication and usage-limit errors are what the spike is
            // testing, so print them in full.
            System.err.println("\nSpike failed:")
            e.printStackTrace()
            1
        } finally {
            acpScope.cancel()
            process.destroy()
        }
    }
    exitProcess(exitCode)
}

private suspend fun hello(acpScope: CoroutineScope, process: Process) {
    val reader = process.inputStream.bufferedReader()
    val writer = process.outputStream.bufferedWriter()
    val transport = StdioTransport(
        parentScope = acpScope,
        ioDispatcher = Dispatchers.IO,
        input = flow {
            while (true) {
                val line = reader.readLine() ?: break
                emit(line)
            }
        }.flowOn(Dispatchers.IO),
        output = { line ->
            withContext(Dispatchers.IO) {
                writer.write(line)
                writer.write("\n")
                writer.flush()
            }
        },
    )

    val protocol = Protocol(acpScope, transport)
    // The client registers its handlers in init, so it must exist before start.
    val client = Client(protocol)
    protocol.start()

    // Default capabilities: no file system, no terminal.
    val agentInfo = client.initialize(
        ClientInfo(implementation = Implementation(name = "mentes-acp-spike", version = "0.1.0"))
    )
    println("Agent: ${agentInfo.implementation}")
    println("Auth methods offered:")
    agentInfo.authMethods.forEach { println("  ${it.id} -- ${it.name} -- ${it.description}") }
    // No authenticate call on purpose: the question is whether the stored
    // claude.ai login is used without one.

    // An empty directory, so the agent sees none of the developer's files.
    val cwd = Files.createTempDirectory("mentes-acp-spike").toString()
    val session = client.newSession(SessionCreationParameters(cwd, emptyList())) { _, _ ->
        RejectingOperations()
    }
    println("Session ${session.sessionId} in $cwd\n")

    session.prompt(listOf(ContentBlock.Text("Hello"))).collect { event ->
        when (event) {
            is Event.SessionUpdateEvent -> {
                val update = event.update
                if (update is SessionUpdate.AgentMessageChunk) {
                    (update.content as? ContentBlock.Text)?.let {
                        print(it.text)
                        System.out.flush()
                    }
                } else {
                    println("\n[update] $update")
                }
            }
            is Event.PromptResponseEvent -> println("\n\nStop reason: ${event.response.stopReason}")
        }
    }
}

private class RejectingOperations : ClientSessionOperations {
    override suspend fun requestPermissions(
        toolCall: SessionUpdate.ToolCallUpdate,
        permissions: List<PermissionOption>,
        _meta: JsonElement?,
    ): RequestPermissionResponse {
        println("\n[permission rejected] $toolCall")
        val reject = permissions.firstOrNull { it.kind == PermissionOptionKind.REJECT_ONCE }
        val outcome = if (reject != null) {
            RequestPermissionOutcome.Selected(reject.optionId)
        } else {
            RequestPermissionOutcome.Cancelled
        }
        return RequestPermissionResponse(outcome)
    }

    override suspend fun notify(notification: SessionUpdate, _meta: JsonElement?) {
        println("\n[notify] $notification")
    }
}
