package com.campus.network.core.data

import com.campus.network.core.model.CallLogCodec
import com.campus.network.core.model.CallLogDirection
import com.campus.network.core.model.CallLogOutcome
import com.campus.network.core.model.CallMediaKind
import com.campus.network.core.model.CallSession
import com.campus.network.core.model.CallSessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogCodecTest {

    @Test
    fun `encode and parse round trips voice call duration`() {
        val messageId = CallLogCodec.messageIdForSession("call_123")
        val text = CallLogCodec.encodeMessageText(
            mediaKind = CallMediaKind.AUDIO,
            outcome = CallLogOutcome.COMPLETED,
            durationSeconds = 134
        )
        assertEquals("Voice call · 2:14", text)

        val parsed = CallLogCodec.parseMessage(messageId, text, isMine = true)
        assertNotNull(parsed)
        assertEquals("call_123", parsed!!.sessionId)
        assertEquals(CallMediaKind.AUDIO, parsed.mediaKind)
        assertEquals(CallLogOutcome.COMPLETED, parsed.outcome)
        assertEquals(CallLogDirection.OUTGOING, parsed.direction)
        assertEquals(134, parsed.durationSeconds)
    }

    @Test
    fun `encode and parse round trips missed video call`() {
        val messageId = CallLogCodec.messageIdForSession("call_missed_1")
        val text = CallLogCodec.encodeMessageText(
            mediaKind = CallMediaKind.VIDEO,
            outcome = CallLogOutcome.MISSED
        )
        assertEquals("Missed video call", text)

        val incoming = CallLogCodec.parseMessage(messageId, text, isMine = false)!!
        assertEquals(CallMediaKind.VIDEO, incoming.mediaKind)
        assertEquals(CallLogOutcome.MISSED, incoming.outcome)
        assertEquals(CallLogDirection.INCOMING, incoming.direction)
        assertEquals(0, incoming.durationSeconds)
        assertEquals("Missed video call", CallLogCodec.threadPreviewText(incoming))

        val outgoing = CallLogCodec.parseMessage(messageId, text, isMine = true)!!
        assertEquals(CallLogDirection.OUTGOING, outgoing.direction)
        assertEquals("Video call · No answer", CallLogCodec.threadPreviewText(outgoing))
    }

    @Test
    fun `non-call message id returns null`() {
        assertNull(CallLogCodec.parseMessage("msg_abc", "Missed voice call", isMine = false))
    }

    @Test
    fun `stale ringing session maps to missed call from call session`() {
        val session = CallSession(
            id = "call_stale",
            channelId = "dm_a_b",
            callerId = "user_a",
            callerName = "Alice",
            calleeId = "user_b",
            calleeName = "Bob",
            mediaKind = CallMediaKind.AUDIO,
            status = CallSessionStatus.RINGING,
            createdAtEpochMs = 1_000L
        )
        val metaForCallee = CallLogCodec.fromCallSession(session, currentUserId = "user_b")
        assertEquals(CallLogDirection.INCOMING, metaForCallee.direction)
        assertEquals(CallLogOutcome.MISSED, metaForCallee.outcome)

        val metaForCaller = CallLogCodec.fromCallSession(session, currentUserId = "user_a")
        assertEquals(CallLogDirection.OUTGOING, metaForCaller.direction)
        assertEquals(CallLogOutcome.MISSED, metaForCaller.outcome)
    }

    @Test
    fun `human duration formats hours minutes and seconds cleanly`() {
        assertEquals("", CallLogCodec.formatHumanDuration(0))
        assertEquals("42 sec", CallLogCodec.formatHumanDuration(42))
        assertEquals("2 min 14 sec", CallLogCodec.formatHumanDuration(134))
        assertEquals("1 hr 5 min", CallLogCodec.formatHumanDuration(3900))
        assertTrue(CallLogCodec.isCallLogMessageId("call_log_xyz"))
    }
}
