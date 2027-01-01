package io.github.chenfish666.podspanel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductIdTest {

    @Test
    fun `the product number of a paired device gives its model`() {
        // As Linux lists them: v004Cp2014 is the AirPods Pro 2, v004Cp200F the AirPods 2.
        assertEquals(PodModel.AIRPODS_PRO_2, PodModel.fromCode(ProductId.modelCode(1, 0x004C, 0x2014)!!))
        assertEquals(PodModel.AIRPODS_2, PodModel.fromCode(ProductId.modelCode(1, 0x004C, 0x200F)!!))
        assertEquals(PodModel.AIRPODS_5_WIRELESS, PodModel.fromCode(ProductId.modelCode(1, 0x004C, 0x2030)!!))
    }

    @Test
    fun `records of other devices are ignored`() {
        assertNull(ProductId.modelCode(1, 0x0075, 0x2014))
        assertNull(ProductId.modelCode(2, 0x004C, 0x2014))
        assertNull(ProductId.modelCode(1, 0x004C, 0x7001))
    }
}
