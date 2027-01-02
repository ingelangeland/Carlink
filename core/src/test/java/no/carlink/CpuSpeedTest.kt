package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CpuSpeedTest {
    private val dir = "/sys/devices/system/cpu"
    private fun core(i: Int, now: Any?, limit: Any? = 2016000, own: Any? = 2016000) = listOfNotNull(
        now?.let { "$dir/cpu$i/cpufreq/scaling_cur_freq:$it" }, limit?.let { "$dir/cpu$i/cpufreq/scaling_max_freq:$it" }, own?.let { "$dir/cpu$i/cpufreq/cpuinfo_max_freq:$it" })
    private fun cores(on: String, all: String = "0-7") = listOf("$dir/online:$on", "$dir/present:$all")

    @Test fun `the fastest core is shown, and low speed at rest is not a limit`() {
        val s = CpuSpeed.of(cores("0-7") + (0..7).flatMap { core(it, if (it == 5) 1804800 else 652800) })!!
        assertEquals("1.8 of 2.0 GHz", s.text()); assertFalse(s.limited)
        val rest = CpuSpeed.of(cores("0-7") + (0..7).flatMap { core(it, 652800) })!!
        assertEquals("0.7 of 2.0 GHz", rest.text()); assertFalse(rest.limited)
    }
    @Test fun `a lowered limit on one core is told`() {
        val s = CpuSpeed.of(cores("0-7") + (0..7).flatMap { core(it, 1401600, if (it == 3) 1401600 else 2016000) })!!
        assertEquals("1.4 of 2.0 GHz · limited", s.text()); assertTrue(s.limited); assertEquals(1401600L, s.limitKhz)
    }
    @Test fun `cores that are off are told, also when their files are gone`() {
        val s = CpuSpeed.of(cores("0-3,6") + listOf(0, 1, 2, 3, 6).flatMap { core(it, 2016000) })!!
        assertEquals("2.0 of 2.0 GHz · limited", s.text()); assertEquals(5, s.coresOn); assertEquals(8, s.cores)
    }
    @Test fun `cores with different own speeds are measured against their own`() {
        val s = CpuSpeed.of(cores("0-7") + (0..3).flatMap { core(it, 1036800, 1843200, 1843200) } + (4..7).flatMap { core(it, 1036800, 2208000, 2208000) })!!
        assertEquals("1.0 of 2.2 GHz", s.text()); assertFalse(s.limited)
    }
    @Test fun `without speed there is nothing to show`() {
        assertNull(CpuSpeed.of(emptyList())); assertNull(CpuSpeed.of(cores("0-7")))
        assertNull(CpuSpeed.of(cores("0-7") + core(0, null))); assertNull(CpuSpeed.of(cores("0-7") + core(0, 1804800, 2016000, null)))
    }
    @Test fun `missing limit or core list is not a limit`() {
        val s = CpuSpeed.of(core(0, 1804800, null))!!
        assertEquals("1.8 of 2.0 GHz", s.text()); assertFalse(s.limited); assertNull(s.coresOn)
    }
    @Test fun `empty and strange lines are left out`() {
        val odd = listOf("", ":", "grep: bad", "$dir/online:", "$dir/present:x-y", "$dir/cpu9/cpufreq/scaling_cur_freq:<unknown>", "$dir/cpu8/cpufreq/scaling_max_freq:0",
            "$dir/cpu99999999999/cpufreq/scaling_cur_freq:1804800", "$dir/cpu7/cpufreq/scaling_cur_freq:99999999999999999999")
        assertNull(CpuSpeed.of(odd))
        val s = CpuSpeed.of(odd + core(0, " 1804800 "))!!
        assertEquals("1.8 of 2.0 GHz", s.text()); assertFalse(s.limited)
    }
    @Test fun `counting cores`() {
        assertEquals(8, CpuSpeed.count("0-7")); assertEquals(1, CpuSpeed.count("0")); assertEquals(5, CpuSpeed.count("0-3,6"))
        for (bad in listOf("", "-", "7-3", "0-", "a", "0,,1")) assertNull(bad, CpuSpeed.count(bad))
    }

    @Test fun `one line for the log with the worst that was seen`() {
        val seen = SystemSeen(1_000); assertNull(seen.line(5_000))
        seen.temperature("cpu0", 55.4); seen.temperature("cpu3", 61.9); seen.temperature("cpu1", 58.0)
        seen.speed(CpuSpeed.of(cores("0-7") + core(0, 1804800))!!)
        assertEquals("system: 42 s open, temperature highest 61 °C (cpu3), speed limit lowest 2.0 of 2.0 GHz, cores 8 of 8", seen.line(43_000))
        seen.speed(CpuSpeed.of(cores("0-5") + core(0, 1401600, 1401600))!!); seen.speed(CpuSpeed.of(cores("0-7") + core(0, 1804800))!!)
        assertEquals("system: 42 s open, temperature highest 61 °C (cpu3), speed limit lowest 1.4 of 2.0 GHz, cores 6 of 8", seen.line(43_000))
    }
    @Test fun `the log line leaves out what was not read`() {
        val t = SystemSeen(0); t.temperature("cpu0", 50.0); assertEquals("system: 3 s open, temperature highest 50 °C (cpu0)", t.line(3_000))
        val s = SystemSeen(0); s.speed(CpuSpeed.of(core(0, 1804800, null))!!); assertNull(s.line(3_000))
    }
}
