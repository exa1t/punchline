package com.pill.island.setup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockListTest {
    private val app = "com.pill.island"

    @Test
    fun `finds the app for the right user only`() {
        val list = """[{"u":0,"pkgs":["com.other","com.pill.island"]},{"u":-100,"pkgs":["com.x"]}]"""
        assertTrue(isInLockList(list, 0, app))
        assertFalse(isInLockList(list, 10, app))
    }

    @Test
    fun `is not fooled by similar names, empty lists or nonsense`() {
        assertFalse(isInLockList("""[{"u":0,"pkgs":["com.pill.island.other"]}]""", 0, app))
        assertFalse(isInLockList("""[{"u":0,"pkgs":[]},{"u":-100,"pkgs":["com.pill.island"]}]""", 0, app))
        assertFalse(isInLockList("", 0, app))
        assertFalse(isInLockList("not a list", 0, app))
    }
}
