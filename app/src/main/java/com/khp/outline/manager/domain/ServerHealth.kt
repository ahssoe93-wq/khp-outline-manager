package com.khp.outline.manager.domain

/**
 * v1.0.16 (Phase 3, item 3): SERVER-DOWN decision logic — pure.
 *
 * HARD LESSON (do not weaken this): a false TH-XI down alert once
 * fired from a SINGLE failed check while the server was actually
 * fine, and the user said "don't be hasty next time". So:
 * - ONE failed probe only arms a counter — it NEVER alerts.
 * - The alert fires only at 3 CONSECUTIVE failed probes (each run
 *   re-checks once inside the run, so one run counts as one failure
 *   only when BOTH probes fail).
 * - A successful probe resets the counter to 0. When a down alert
 *   was already sent, that success sends a "back online" notice
 *   instead — recovery is announced only after an alert went out.
 */

/** Consecutive failed probes before a server counts as DOWN. */
const val SERVER_DOWN_FAILURE_THRESHOLD = 3

/** Per-server health state, persisted in SharedPreferences. */
data class ServerHealthState(
    val consecutiveFailures: Int = 0,
    val downAlertSent: Boolean = false,
)

/** What one probe outcome does. */
sealed interface ServerHealthDecision {
    /** Nothing to send (armed, still counting, or still fine). */
    data object NoAction : ServerHealthDecision

    /** The counter reached 3 — send the down alert. */
    data object AlertDown : ServerHealthDecision

    /** Was down-alerted, now reachable again — send "back online". */
    data object AlertRecovered : ServerHealthDecision
}

/**
 * Pure next-state + decision for one probe result.
 * - Success: failures reset to 0; if an alert was out, recover it.
 * - Failure: failures + 1; alert only when the count reaches 3 AND
 *   no alert is already out (a server already alerted stays alerted
 *   without re-notifying on every run).
 */
fun nextServerHealth(
    state: ServerHealthState,
    probeOk: Boolean,
): Pair<ServerHealthState, ServerHealthDecision> {
    if (probeOk) {
        return if (state.downAlertSent) {
            ServerHealthState(0, false) to ServerHealthDecision.AlertRecovered
        } else {
            ServerHealthState(0, false) to ServerHealthDecision.NoAction
        }
    }
    val failures = state.consecutiveFailures + 1
    return if (failures >= SERVER_DOWN_FAILURE_THRESHOLD && !state.downAlertSent) {
        ServerHealthState(failures, true) to ServerHealthDecision.AlertDown
    } else {
        ServerHealthState(failures, state.downAlertSent) to ServerHealthDecision.NoAction
    }
}
