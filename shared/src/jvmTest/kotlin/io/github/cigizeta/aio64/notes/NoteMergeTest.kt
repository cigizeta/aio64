package io.github.cigizeta.aio64.notes

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Devices and a server, with a note between them. */
class NoteMergeTest {
    private var server = ServerNote()
    private val devices = MutableList(3) { DeviceNote() }
    private var ids = 0

    private fun edit(device: Int, text: String) {
        devices[device] = devices[device].edited(text)
    }

    /** Sends what [device] has to send; its answer is still to come. */
    private fun send(device: Int) {
        devices[device] = devices[device].sending("change ${ids++}")
        devices[device].sent?.let { server = server.receive(it) }
    }

    private fun receive(device: Int, answer: NoteAnswer = server.answer(devices[device].version)) {
        devices[device] = devices[device].received(answer)
        assertTrue(devices[device].agreesWith(answer))
    }

    private fun sync(vararg which: Int) {
        for (device in which) {
            do {
                send(device)
                receive(device)
            } while (!devices[device].isSynced)
        }
    }

    private fun assertAll(text: String, exists: Boolean = true) {
        for (device in devices) assertEquals(text to exists, device.text to device.exists)
        assertEquals(text to exists, server.text to server.exists)
    }

    @Test
    fun aNoteGoesFromOneDeviceToTheOthers() {
        edit(0, "the start")
        assertFalse(devices[0].isSynced)
        sync(0, 1, 2)
        assertAll("the start")
        edit(1, "the start, again")
        sync(1, 0, 2)
        assertAll("the start, again")
        assertEquals(2, server.version)
        assertFalse(server.changes.any { it.merged })
    }

    @Test
    fun editsMadeOfflineAreMerged() {
        edit(0, "[e4 e5; Nf3]")
        sync(0, 1, 2)
        edit(0, "[e4 c5; Nf3]")
        edit(0, "Sicilian [e4 c5; Nf3]")
        edit(1, "[e4 e5; Nc3]")
        sync(0, 1, 0, 2)
        assertAll("Sicilian [e4 c5; Nc3]")
        assertEquals(listOf(false, false, true), server.changes.map { it.merged })
    }

    @Test
    fun whatIsTypedWhileAnEditIsOnItsWayWaits() {
        edit(0, "one")
        send(0)
        edit(0, "one two")
        edit(1, "zero ")
        sync(1)
        assertEquals("one" to null, server.changes.first().change.edit.apply("") to devices[1].sent)
        receive(0)
        assertEquals("one two", devices[0].text.replace("zero ", ""))
        sync(0, 1, 2)
        assertEquals(1, devices.map { it.text }.distinct().size)
        assertEquals(server.text, devices[0].text)
    }

    @Test
    fun anAnswerLostAndAnEditSentTwiceDoNoHarm() {
        edit(0, "one")
        send(0)
        send(0)
        assertEquals(1, server.version)
        val answer = server.answer(0)
        receive(0, answer)
        receive(0, answer)
        sync(1, 2)
        assertAll("one")
    }

    @Test
    fun aDeletedNoteEditedElsewhereComesBack() {
        for (deletionFirst in listOf(true, false)) {
            edit(0, "one")
            sync(0, 1, 2)
            devices[0] = devices[0].deleted()
            edit(1, "one two")
            if (deletionFirst) sync(0, 1) else sync(1, 0)
            sync(0, 1, 2)
            assertAll("one two")
        }
    }

    @Test
    fun aNoteDeletedOnTwoDevicesStaysDeleted() {
        edit(0, "one")
        sync(0, 1, 2)
        devices[0] = devices[0].deleted()
        // Edited, then deleted by who had seen the edit.
        edit(1, "one two")
        sync(1)
        devices[1] = devices[1].deleted()
        sync(1, 0, 1, 2)
        assertAll("one two", exists = false)
        edit(2, "new")
        sync(2, 0, 1)
        assertAll("new")
    }

    @Test
    fun aDifferentTextIsNoticed() {
        edit(0, "one")
        sync(0)
        assertFalse(devices[0].copy(text = "two").agreesWith(server.answer(1)))
        assertFalse(devices[0].copy(exists = false).agreesWith(server.answer(1)))
    }

    @Test
    fun atRandomEveryoneEndsWithTheSameText() {
        val random = Random(64)
        repeat(3_000) { round ->
            server = ServerNote()
            devices.indices.forEach { devices[it] = DeviceNote() }
            // Answers on their way, which may arrive late or never.
            val answers = mutableListOf<Pair<Int, NoteAnswer>>()
            repeat(40) {
                val device = random.nextInt(devices.size)
                when (random.nextInt(10)) {
                    in 0..3 -> edit(device, random.edited(devices[device].text))
                    4 -> devices[device] = devices[device].deleted()
                    // Made, and lost before it reaches the server.
                    5 -> devices[device] = devices[device].sending("change ${ids++}")
                    6, 7 -> {
                        send(device)
                        answers += device to server.answer(devices[device].version)
                    }
                    8 -> receive(device)
                    else -> answers.randomOrNull(random)?.let { (to, answer) -> receive(to, answer) }
                }
            }
            sync(0, 1, 2)
            sync(0, 1, 2)
            assertEquals(List(3) { server.text to server.exists }, devices.map { it.text to it.exists }, "round $round")
            assertTrue(devices.all { it.version == server.version })
            assertWhole(server.text)
        }
    }
}
