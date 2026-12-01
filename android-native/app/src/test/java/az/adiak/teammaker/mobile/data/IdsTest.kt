package az.adiak.teammaker.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Test

class IdsTest {

    @Test
    fun bareIdGetsClassroomDomain() {
        assertEquals("ali@classroom.app", normalizeId("ali"))
    }

    @Test
    fun idIsTrimmedAndLowercased() {
        assertEquals("ali.m@classroom.app", normalizeId("  ALI.M "))
    }

    @Test
    fun fullEmailIsKept() {
        assertEquals("teacher@school.example", normalizeId("Teacher@school.example"))
    }

    @Test
    fun idWithAtSignIsNotRewritten() {
        assertEquals("a@b", normalizeId("a@b"))
    }
}
