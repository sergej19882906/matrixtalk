package com.matrix.messenger.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals

class TypographyScaleTest {

    private val typography = Typography(
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp),
    )

    @Test
    fun theTextScalesWithTheFontSize() {
        val scaled = typography.scaled(1.5f)
        assertEquals(21.sp, scaled.bodyMedium.fontSize)
        assertEquals(30.sp, scaled.bodyMedium.lineHeight)
        assertEquals(16.5.sp, scaled.labelSmall.fontSize)
    }

    @Test
    fun theUsualSizeChangesNothing() {
        val scaled = typography.scaled(1f)
        assertEquals(typography.bodyMedium.fontSize, scaled.bodyMedium.fontSize)
        assertEquals(typography.bodyMedium.lineHeight, scaled.bodyMedium.lineHeight)
    }

    @Test
    fun aSizeInEmIsLeftAlone() {
        val em = Typography(bodyMedium = TextStyle(fontSize = 1.em, lineHeight = 1.2.em))
        val scaled = em.scaled(2f)
        assertEquals(TextUnitType.Em, scaled.bodyMedium.fontSize.type)
        assertEquals(TextUnitType.Em, scaled.bodyMedium.lineHeight.type)
    }
}
