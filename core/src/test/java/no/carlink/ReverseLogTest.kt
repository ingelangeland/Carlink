package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

/** Linjene er fra bilens egen logg 9. og 10. desember. */
class ReverseLogTest {
    private val into = "onHandleReverseAndAvm:100 arg1=1"
    private val start = "onReceive:com.spd.action.ntg.reverse.START,sReverse:0,sParkRadar:0,sIsExitActivity:false"
    private val top = "setTopActivity:false,sReverse:1,sParkRadar:0"
    private val out = "onHandleReverseAndAvm:100 arg1=0"
    private val stop = "onReceive:com.spd.action.ntg.reverse.STOP,sReverse:1,sParkRadar:0,sIsExitActivity:true"

    @Test fun inReverse() { assertEquals(true, ReverseLog.last("$into\n$start\n$top\n")) }
    @Test fun reverseEnded() { assertEquals(false, ReverseLog.last("$into\n$start\n$top\n$out\n$stop\n")) }
    @Test fun startLineWithOldState() { assertEquals(true, ReverseLog.last(start)) }
    @Test fun otherMessagesSayNothing() {
        assertEquals(null, ReverseLog.last("--------- beginning of main\nonHandleReverseAndAvm:140057 arg1=1\nonReceive:com.spd.action.ntg.radar.START,sReverse:0\n"))
    }
    @Test fun drivingForward() { assertEquals(false, ReverseLog.last("setTopActivity:true,sReverse:0,sParkRadar:0")) }
}
