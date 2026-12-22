package no.carlink

import no.carlink.PlayerState.Now
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Linjene er fra bilen 22. desember 2026. */
class PlayerStateTest {
    private val restoring = "12-22 13:59:39.776 21867 21867 W QueueRestorationCtlr: restore(START_PLAYING)\n" +
        "12-22 13:59:41.638 21867 21867 W QueueRestorationCtlr: Queue is already being restored.\n"
    private val loading = restoring + "12-22 13:59:43.428 21867 21867 W QueueRestorationCtlr: Restoration successful. Replacing queue contents. MusicPlaybackQueueState {\n" +
        "12-22 13:59:43.428 21867 21867 W QueueRestorationCtlr: }\n" +
        "12-22 14:46:21.412 21867 21867 E YT.mlplayer: MedialibPlayer.stopVideo(), STOPPAGE_REASON_UNKNOWN\n" +
        "12-22 14:46:21.454 21867 21867 E YT.mlplayer: MedialibPlayer.loadOnesieVideo(cpn=x positionMs=7007 audioOnly=true)\n"

    @Test fun fetchingTheQueueIsWork() { assertEquals(Now.WORKING, PlayerState.read(restoring)); assertEquals(Now.WORKING, PlayerState.read(loading)) }

    @Test fun anEmptyQueueIsSeen() = assertEquals(Now.EMPTY, PlayerState.read(loading +
        "12-22 14:46:29.045 21867 21867 W QueueRestorationCtlr: restore(START_PLAYING)\n" +
        "12-22 14:46:29.146 21867 21867 W QueueRestorationCtlr: Succeeded in fetching persisted queue but queue was empty\n"))

    @Test fun aNewSongAfterAnEmptyQueueIsWorkAgain() = assertEquals(Now.WORKING, PlayerState.read(
        "W QueueRestorationCtlr: Succeeded in fetching persisted queue but queue was empty\nE YT.mlplayer: MedialibPlayer.loadVideo(cpn=x playWhenReady=true)\n"))

    @Test fun nothingKnown() {
        assertEquals(Now.UNKNOWN, PlayerState.read("")); assertEquals(Now.UNKNOWN, PlayerState.read("--------- beginning of main\n"))
        assertEquals(Now.UNKNOWN, PlayerState.read(loading + "E YT.mlplayer: MedialibPlayerEvents[40].onStopped()\n"))
    }

    /** 22. desember 14:46: køen var hentet etter 3,8 s, og sangen lastet da appen ble åpnet etter 5 s. */
    @Test fun neverOpenedWhileItIsBusyAsThatDay() {
        assertTrue(PlayerState.openAfterMs(PlayerState.YTM, Now.WORKING) > 15_000)
        assertTrue(PlayerState.openAfterMs(PlayerState.YTM, Now.UNKNOWN) > 10_000)
        assertEquals(5_000L, PlayerState.openAfterMs("com.aspiro.tidal", Now.UNKNOWN))
    }
}
