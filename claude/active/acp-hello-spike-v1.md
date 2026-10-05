# ACP Hello Spike -- Plan v1

*Status: design agreed in part, not implemented. Continues
mentes-design-summary.md, section 11, first open question.*

## Goal

Prove that Mentes (Kotlin) can talk to Claude through ACP using the
developer's **personal claude.ai subscription** (Pro or Max), not an API key.
A single "Hello" prompt with a streamed reply is enough.

This is the feasibility gate for the LLM integration. A failure here does
**not** make the project infeasible: the fallback (see below) drives the
Claude Code CLI directly, which is supported for personal use with one's own
subscription. It would only rule out the ACP route.

## Findings so far (October 2026)

- **ACP Kotlin SDK** -- `com.agentclientprotocol:acp`, on Maven Central,
  latest release **0.30.1**. MIT. Needs Kotlin 2.2.20+ (we use 2.4.20).
  Provides `StdioTransport`, `Protocol`, `Client`, `ClientSupport`,
  `ClientSessionOperations`. The "0.1.0-SNAPSHOT" note in the design summary
  is outdated. The README example targets an older API; check the 0.30.1
  API before coding.
- **claude-agent-acp** -- `npm install @agentclientprotocol/claude-agent-acp@preview`,
  Apache 2.0, needs Node. Subscription support is **unconfirmed**:
  - For: the JetBrains "Subscription ACP Agent" plugin states the adapter
    supports subscriptions by default; the login is read from
    `~/.claude/.credentials.json` (Linux) after `claude auth login`. A
    `--hide-claude-auth` flag lets hosts hide that option.
  - Against: an OpenClaw issue (March 2026) reports an API key is required;
    a Zed issue (August 2026, untriaged) reports subscription login missing
    in Zed 1.13.2.
  - Working hypothesis: the adapter supports it; some hosts hide or break it.
    Only a local test settles this.
- If `ANTHROPIC_API_KEY` is set, Claude Code silently uses API billing.
  It must be unset.
- The VS Code extension bundles its own `claude` binary, not on PATH.
  Install the standalone CLI with the native installer
  (`curl -fsSL https://claude.ai/install.sh | bash`).

## Step 0 -- manual checks (developer, outside Mentes)

Run on the PC logged in with the personal account:

1. `claude auth status` -- shows a claude.ai login, personal Pro/Max.
2. `env | grep ANTHROPIC` -- prints nothing.
3. `node --version` -- 18 or newer.
4. `npx @agentclientprotocol/claude-agent-acp@preview` -- starts and waits
   silently on stdin (Ctrl+C to quit).

Never print `~/.claude/.credentials.json`; `ls -l` is enough to check it
exists.

## Step 1 -- Kotlin hello

1. Launch the adapter with `ProcessBuilder`; wire its stdin/stdout into the
   SDK `StdioTransport`; forward its stderr to the console.
2. `initialize`, then `session/new` with no MCP servers.
3. Prompt "Hello"; print streamed text chunks as they arrive.
4. Reject every permission request: no file edits, no shell.
5. Print authentication and usage-limit errors in full -- that is exactly
   what the spike is testing.

Run with `./gradlew :acpSpike:run`.

**Success:** a streamed reply arrives, and the claude.ai usage page shows it
against the subscription, not API usage.

## Decisions

- **Account:** personal claude.ai subscription. Decided.
- **Location:** throwaway Gradle module `acpSpike/` with a plain JVM `main`,
  keeping `composeApp` clean. Proposed, awaiting confirmation.
- **Fallback if Step 0 or Step 1 fails on auth:** a CLI-direct hello via
  `claude -p --output-format stream-json`, same module. Proposed, awaiting
  confirmation.

## Licensing note

The adapter and Claude Code are installed by the user, never bundled with
the GPLv3 release.

## Next actions

1. Developer runs Step 0 on the personal PC and reports the output.
2. Confirm the two proposed decisions.
3. Write the module (`settings.gradle.kts` include, `acpSpike/build.gradle.kts`
   with `jvmToolchain(25)`, the `acp` dependency, the `application` plugin,
   one `Main.kt`).
