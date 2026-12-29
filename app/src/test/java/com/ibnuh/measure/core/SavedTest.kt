package com.ibnuh.measure.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SavedTest {
    @Test fun `comes back as it was written`() {
        val all = listOf(
            Saved(2, 1.234f, false, "Kitchen shelf, left"), Saved(1, 0.72f, true, ""), Saved(0, 1e-5f, false, " ½ door 门 "),
        )
        assertEquals(all, savedFromText(all.toText()))
    }

    @Test fun `a line break in a name does not split it`() {
        assertEquals("a b", savedFromText(listOf(Saved(1, 1f, false, "a\nb")).toText()).single().name)
    }

    @Test fun `skips what it cannot read`() {
        assertEquals(emptyList<Saved>(), savedFromText(""))
        assertEquals(listOf(Saved(5, 2f, true, "ok")), savedFromText("nonsense\nx 1.0 true a\n5 2.0 true ok\n6 2.0"))
    }
}
