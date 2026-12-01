package az.adiak.teammaker.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnapshotTest {

    private fun profile(id: String, name: String, points: Int, group: Long? = null, tag: String? = "9A") =
        Profile(id = id, name = name, points = points, groupId = group, classTag = tag)

    private val me = profile("u1", "Ayan", 120, group = 3)

    private fun snapshot(profiles: List<Profile>, groups: List<Group> = emptyList()) = Snapshot(
        me = me,
        access = null,
        profiles = profiles,
        groups = groups,
    )

    @Test
    fun rankCountsOnlyBetterClassmates() {
        val s = snapshot(
            listOf(
                me,
                profile("u2", "Elvin", 200),
                profile("u3", "Leyla", 300),
                profile("u4", "Tural", 30),
            ),
        )
        assertEquals(3, s.classRank)
        assertEquals(4, s.classSize)
    }

    @Test
    fun rankIsOneWhenStudentLeads() {
        val s = snapshot(listOf(me, profile("u2", "Elvin", 10)))
        assertEquals(1, s.classRank)
    }

    @Test
    fun classmatesInOtherClassesAreIgnored() {
        val s = snapshot(
            listOf(
                me,
                profile("u2", "Elvin", 999, tag = "10B"),
                profile("u3", "Leyla", 60),
            ),
        )
        assertEquals(2, s.classSize)
        assertEquals(1, s.classRank)
    }

    @Test
    fun averageUsesTheClassCohort() {
        val s = snapshot(listOf(me, profile("u2", "Elvin", 60)))
        assertEquals(90, s.classAverage)
    }

    @Test
    fun emptyCohortDoesNotDivideByZero() {
        val s = Snapshot(me = me, access = null, profiles = emptyList())
        assertEquals(0, s.classAverage)
        assertEquals(0, s.classSize)
    }

    @Test
    fun groupHolderResolvesMyGroup() {
        val groups = listOf(Group(id = 3, name = "Şahinlər", capacity = 5), Group(id = 4, name = "Qartallar", capacity = 5))
        assertEquals("Şahinlər", snapshot(emptyList(), groups).myGroup?.name)
        assertNull(Snapshot(me = profile("u9", "Solo", 0, group = null), access = null).myGroup)
    }

    @Test
    fun medalsComeFromUserTags() {
        val s = Snapshot(
            me = me,
            access = null,
            tags = listOf(Tag(id = 1, name = "İdman ulduzu"), Tag(id = 2, name = "Kitab qurdu")),
            userTags = listOf(UserTag(userId = "u1", tagId = 2), UserTag(userId = "u2", tagId = 1)),
        )
        assertEquals(listOf("Kitab qurdu"), s.myTags.map { it.name })
    }

    @Test
    fun cacheRoundTripKeepsTheView() {
        val s = snapshot(listOf(me, profile("u2", "Elvin", 60)))
        val restored = s.toDto(savedAt = 42L).toSnapshot()
        assertEquals(s.me, restored.me)
        assertEquals(s.profiles, restored.profiles)
        assertEquals(s.classRank, restored.classRank)
    }
}
