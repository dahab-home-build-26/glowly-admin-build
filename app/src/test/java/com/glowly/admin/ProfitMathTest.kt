package com.glowly.admin

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * حساب المكسب على الأوردرات الحقيقية التسعة (الأرقام اللي اتقريت من الجدول بقراءة بس).
 * أي تغيير في profitOf لازم يعدّي من هنا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ProfitMathTest {

    private fun row(
        ref: String, total: Double, paid: Double, cost: Double?,
        shipCharged: Double?, shipPaid: Double?, status: String = "confirmed"
    ): OrderRow {
        val j = JSONObject()
        j.put("ref", ref)
        j.put("total", total)
        j.put("paid_amount", paid)
        j.put("upfront", paid)
        if (paid > 0) j.put("deposit_amount", paid) else j.put("deposit_amount", JSONObject.NULL)
        if (cost != null) j.put("product_cost", cost) else j.put("product_cost", JSONObject.NULL)
        if (shipCharged != null) j.put("ship_cost", shipCharged) else j.put("ship_cost", JSONObject.NULL)
        if (shipPaid != null) j.put("ship_paid", shipPaid) else j.put("ship_paid", JSONObject.NULL)
        j.put("status", status)
        // مفيش items_json: البيع بيتاخد من الإجمالي − الشحن
        return OrderRow(ref, ref, "عميلة", "01000000000", status, "%.0f".format(total), "whatsapp", "", j)
    }

    private val real = listOf(
        row("GLW-4820", 260.0, 90.0, 100.0, 80.0, null),
        row("GLW-6307", 290.0, 150.0, 100.0, 120.0, null),
        row("GLW-3578", 250.0, 80.0, 100.0, 70.0, null),
        row("GLW-6053", 265.0, 90.0, 100.0, 85.0, null),
        row("GLW-1347", 250.0, 100.0, 100.0, 80.0, null),
        row("GLW-6308", 620.0, 200.0, 385.0, 70.0, null),
        row("GLW-7412", 290.0, 290.0, 100.0, 110.0, null),
        row("GLW-2659", 240.0, 0.0, 80.0, 80.0, 80.0),
        row("GLW-371240", 245.0, 0.0, null, 65.0, null)
    )

    @Test
    fun perOrderNumbers() {
        val costs = emptyMap<String, Double>()
        val realized = real.map { profitOf(it, costs).realized }
        assertEquals(listOf(-10.0, 50.0, -20.0, -10.0, 0.0, -185.0, 190.0, -160.0, null), realized)

        val expected = real.map { profitOf(it, costs).expected }
        assertEquals(listOf(160.0, 190.0, 150.0, 165.0, 150.0, 235.0, 190.0, 80.0, null), expected)

        assertTrue(profitOf(real.last(), costs).costMissing)
    }

    @Test
    fun totals() {
        val costs = emptyMap<String, Double>()
        val realized = real.sumOf { profitOf(it, costs).realized ?: 0.0 }
        val expected = real.sumOf { profitOf(it, costs).expected ?: 0.0 }
        val collected = real.sumOf { orderPaid(it) }
        val due = real.sumOf { (profitOf(it, costs).orderTotal - orderPaid(it)).coerceAtLeast(0.0) }

        assertEquals(-145.0, realized, 0.001)   // الرقم اللي منار شافته
        assertEquals(1320.0, expected, 0.001)
        assertEquals(1000.0, collected, 0.001)
        assertEquals(1710.0, due, 0.001)
    }

    @Test
    fun shippingLossIsNotZero() {
        val costs = emptyMap<String, Double>()
        // GLW-2659: شحن متحصل 80 ومدفوع 80 → صفر، والتكلفة بتخلي المحقق سالب
        val b = profitOf(real[7], costs)
        assertEquals(0.0, b.shipProfit ?: -1.0, 0.001)
        assertEquals(-160.0, b.realized ?: 0.0, 0.001)

        // خسارة شحن: متحصل أقل من المدفوع
        val loss = row("X", 300.0, 300.0, 100.0, 70.0, 95.0, "delivered")
        assertEquals(-25.0, profitOf(loss, costs).shipProfit ?: 0.0, 0.001)
        assertEquals(175.0, profitOf(loss, costs).realized ?: 0.0, 0.001)
    }

    @Test
    fun missingCostIsNotZero() {
        val costs = emptyMap<String, Double>()
        val b = profitOf(real.last(), costs)
        assertNull(b.realized)
        assertNull(b.expected)
        assertNull(b.productProfit)
        assertTrue(b.costMissing)
    }
}
