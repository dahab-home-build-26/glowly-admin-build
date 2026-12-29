package com.glowly.admin

import android.content.Context
import android.os.Build
import org.json.JSONObject

/**
 * تسجيل توكن الجهاز — **مقفول بالكامل دلوقتي**.
 *
 * مش بيتنادى من أي مكان في التطبيق، ومفيش أي محاولة اتصال.
 * لما مشروع Firebase بتاع المتجر يوصل (google-services.json)، الخطوات:
 *  1) ضيف Firebase Messaging للبناء و`FirebaseMessagingService` بياخد التوكن.
 *  2) حوّل [ENABLED] لـtrue ونده [register] بالتوكن.
 *  3) السيرفر (edge function على insert في glowly_orders) يبعت الإشعار بالتوكن.
 *
 * الجدول المطلوب على السيرفر (service_role ينشئه — مش من التطبيق):
 * ```sql
 * create table public.glowly_devices (
 *   id uuid primary key default gen_random_uuid(),
 *   token text unique not null,
 *   platform text not null default 'android',
 *   app_version text,
 *   device_model text,
 *   updated_at timestamptz not null default now()
 * );
 * alter table public.glowly_devices enable row level security;
 * create policy "devices admin" on public.glowly_devices
 *   for all to authenticated
 *   using (public.is_glowly_admin()) with check (public.is_glowly_admin());
 * ```
 */
object Push {

    /** متعمّد إنها false — مفيش تسجيل توكن ولا إشعارات لحد ما Firebase يبقى موجود. */
    const val ENABLED = false

    /** بينادي عليها الـFCM service لما يبقى موجود. مأمّنة عشان متعملش حاجة وهي مقفولة. */
    fun register(ctx: Context, access: String?, token: String) {
        if (!ENABLED) return
        if (access.isNullOrBlank() || token.isBlank()) return
        val body = JSONObject()
            .put("token", token)
            .put("platform", "android")
            .put("app_version", BuildConfig.VERSION_NAME)
            .put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        runCatching { Supabase.upsertDevice(access, body) }
    }
}
