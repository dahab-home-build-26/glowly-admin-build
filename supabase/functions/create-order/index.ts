// create-order — طريق الكتابة الوحيد المسموح للبوت.
// بياخد حقول محدودة، بيرفض أي حقل تاني، وبيرجع الـref.
// المفتاح اللي البوت بيستخدمه هو x-bot-key (سر في إعدادات الدالة) — مش service_role.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const ALLOWED = [
  "name",
  "phone",
  "extra_phones",
  "address",
  "governorate",
  "items",
  "deposit",
  "source",
  "notes",
  "eye_photo_url",
  "transfer_photo_url",
] as const;

const SOURCES = ["whatsapp", "tiktok", "messenger", "instagram", "site"];
const MAX_BODY = 16 * 1024;
const MAX_ITEMS = 20;

type Body = Record<string, unknown>;

const json = (status: number, obj: unknown) =>
  new Response(JSON.stringify(obj), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });

function fail(status: number, error: string, extra: Record<string, unknown> = {}) {
  return json(status, { ok: false, error, ...extra });
}

function str(v: unknown): string {
  return typeof v === "string" ? v.trim() : "";
}

function num(v: unknown): number | null {
  if (typeof v === "number" && Number.isFinite(v)) return v;
  if (typeof v === "string" && v.trim() !== "") {
    const n = Number(v);
    if (Number.isFinite(n)) return n;
  }
  return null;
}

function digits(v: string): string {
  return v.replace(/[^\d+]/g, "");
}

function newRef(): string {
  // GLW- + ٦ أرقام، ومحاولة تانية لو حصل تصادم
  const n = Math.floor(100000 + Math.random() * 900000);
  return `GLW-${n}`;
}

function cairoToday(): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Cairo" }).format(new Date());
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return fail(405, "method_not_allowed");
  if (Number(req.headers.get("content-length") ?? "0") > MAX_BODY) return fail(413, "body_too_large");

  // ---------- ١) مفتاح البوت ----------
  const botKey = Deno.env.get("BOT_KEY") ?? "";
  const given = req.headers.get("x-bot-key") ?? "";
  if (botKey.length < 24) return fail(500, "server_misconfigured: BOT_KEY مش متظبط");
  if (given.length !== botKey.length) return fail(401, "bad_bot_key");
  let diff = 0;
  for (let i = 0; i < botKey.length; i++) diff |= botKey.charCodeAt(i) ^ given.charCodeAt(i);
  if (diff !== 0) return fail(401, "bad_bot_key");

  // ---------- ٢) الحقول: أي حقل زيادة = رفض ----------
  let raw: Body;
  try {
    raw = (await req.json()) as Body;
  } catch {
    return fail(400, "bad_json");
  }
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return fail(400, "body_must_be_object");

  const unknown = Object.keys(raw).filter((k) => !(ALLOWED as readonly string[]).includes(k));
  if (unknown.length > 0) return fail(400, "unknown_fields", { rejected: unknown });

  // ---------- ٣) التحقق ----------
  const errors: string[] = [];

  const name = str(raw.name);
  if (name.length < 2 || name.length > 80) errors.push("name: لازم ٢..٨٠ حرف");

  const phone = digits(str(raw.phone));
  if (!/^\+?\d{8,15}$/.test(phone)) errors.push("phone: أرقام بس، ٨..١٥ رقم");

  let extraPhones: string[] = [];
  if (raw.extra_phones !== undefined && raw.extra_phones !== null) {
    if (!Array.isArray(raw.extra_phones)) errors.push("extra_phones: لازم لستة أرقام");
    else {
      extraPhones = raw.extra_phones.map((p) => digits(str(p))).filter((p) => p !== "");
      if (extraPhones.some((p) => !/^\+?\d{8,15}$/.test(p))) errors.push("extra_phones: فيه رقم مش مظبوط");
      if (extraPhones.length > 4) errors.push("extra_phones: أقصى ٤ أرقام");
    }
  }

  const address = str(raw.address);
  if (address.length < 5 || address.length > 400) errors.push("address: لازم ٥..٤٠٠ حرف");

  const governorate = str(raw.governorate);
  if (governorate === "") errors.push("governorate: مطلوب");

  const source = str(raw.source) || "whatsapp";
  if (!SOURCES.includes(source)) errors.push(`source: لازم واحد من ${SOURCES.join(" / ")}`);

  const notes = str(raw.notes);
  if (notes.length > 500) errors.push("notes: أقصى ٥٠٠ حرف");

  const eyeUrl = str(raw.eye_photo_url);
  const transferUrl = str(raw.transfer_photo_url);
  for (const [k, v] of [["eye_photo_url", eyeUrl], ["transfer_photo_url", transferUrl]] as const) {
    if (v !== "" && !/^https?:\/\//i.test(v)) errors.push(`${k}: لازم يبدأ بـ http`);
  }

  // البنود
  type Item = { id: string; name: string; qty: number; price: number; cost: number | null };
  const items: Item[] = [];
  if (!Array.isArray(raw.items) || raw.items.length === 0) errors.push("items: لازم بند واحد على الأقل");
  else if (raw.items.length > MAX_ITEMS) errors.push(`items: أقصى ${MAX_ITEMS} بند`);
  else {
    raw.items.forEach((it, i) => {
      if (!it || typeof it !== "object" || Array.isArray(it)) {
        errors.push(`items[${i}]: لازم كائن`);
        return;
      }
      const o = it as Record<string, unknown>;
      const itemUnknown = Object.keys(o).filter((k) => !["id", "name", "qty", "price", "cost"].includes(k));
      if (itemUnknown.length > 0) {
        errors.push(`items[${i}]: حقول مرفوضة ${itemUnknown.join(",")}`);
        return;
      }
      const qty = num(o.qty);
      const price = num(o.price);
      const cost = o.cost === undefined || o.cost === null ? null : num(o.cost);
      const nm = str(o.name);
      const id = str(o.id);
      if (qty === null || !Number.isInteger(qty) || qty < 1 || qty > 99) errors.push(`items[${i}].qty: ١..٩٩`);
      if (price === null || price < 0) errors.push(`items[${i}].price: رقم موجب`);
      if (cost !== null && cost < 0) errors.push(`items[${i}].cost: رقم موجب`);
      if (nm === "" && id === "") errors.push(`items[${i}]: محتاج name أو id`);
      items.push({ id, name: nm, qty: qty ?? 0, price: price ?? 0, cost });
    });
  }

  if (errors.length > 0) return fail(422, "validation_failed", { errors });

  // ---------- ٤) الشحن من إعدادات المتجر ----------
  const supa = createClient(
    Deno.env.get("SUPABASE_URL") ?? "",
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
    { auth: { persistSession: false } },
  );

  const { data: zoneRow, error: zoneErr } = await supa
    .from("glowly_settings")
    .select("value")
    .eq("key", "shipping_zones")
    .maybeSingle();
  if (zoneErr) return fail(500, "settings_read_failed", { detail: zoneErr.message });

  // العمود بيرجع JSONB (array) في المشروع ده، وبيرجع نص في مشاريع تانية — بنقبل الاتنين
  const rawZones = zoneRow?.value;
  let zones: { gov: string; price: number }[] = [];
  try {
    if (typeof rawZones === "string") zones = JSON.parse(rawZones);
    else if (Array.isArray(rawZones)) zones = rawZones as { gov: string; price: number }[];
    else return fail(500, "shipping_zones_corrupt");
  } catch {
    return fail(500, "shipping_zones_corrupt");
  }
  if (zones.length === 0) return fail(500, "shipping_zones_empty");
  const zone = zones.find((z) => str(z.gov) === governorate);
  if (!zone) {
    return fail(422, "unknown_governorate", {
      governorate,
      allowed: zones.map((z) => z.gov),
    });
  }
  const shipCost = num(zone.price) ?? 0;

  // ---------- ٥) الحساب على السيرفر (مش من العميل) ----------
  const itemsTotal = items.reduce((s, it) => s + it.price * it.qty, 0);
  const total = itemsTotal + shipCost;
  const deposit = raw.deposit === undefined || raw.deposit === null ? null : num(raw.deposit);
  if (deposit !== null && (deposit < 0 || deposit > total)) {
    return fail(422, "validation_failed", { errors: ["deposit: لازم بين ٠ والإجمالي"] });
  }
  const payMode = deposit !== null && deposit > 0 ? "deposit" : "full";
  const paid = payMode === "deposit" ? (deposit as number) : total;
  const rest = total - paid;
  const costsKnown = items.filter((it) => it.cost !== null).map((it) => (it.cost as number) * it.qty);
  const productCost = costsKnown.length === items.length && items.length > 0
    ? costsKnown.reduce((a, b) => a + b, 0)
    : null;

  // ---------- ٦) الإدخال ----------
  const now = new Date().toISOString();
  let lastErr = "";
  for (let attempt = 0; attempt < 4; attempt++) {
    const ref = newRef();
    const row = {
      ref,
      name,
      phone,
      extra_phones: extraPhones,
      address,
      governorate,
      shipping_zone: governorate,
      items_json: JSON.stringify(items.map((it) => ({
        id: it.id,
        name: it.name,
        qty: it.qty,
        price: it.price,
        ...(it.cost !== null ? { cost: it.cost } : {}),
      }))),
      total,
      ship_cost: shipCost,
      pay_mode: payMode,
      deposit_amount: payMode === "deposit" ? paid : null,
      paid_amount: paid,
      upfront: paid,
      rest,
      source_channel: source,
      status: "new",
      notes,
      ...(productCost !== null ? { product_cost: productCost } : {}),
      order_date: cairoToday(),
      created_at: now,
      updated_at: now,
      ...(eyeUrl !== "" ? { eye_photo_url: eyeUrl } : {}),
      ...(transferUrl !== "" ? { review_screenshot_url: transferUrl } : {}),
    };

    const { data, error } = await supa.from("glowly_orders").insert(row).select("id, ref, total, paid_amount, rest").single();
    if (!error && data) {
      return json(201, {
        ok: true,
        id: data.id,
        ref: data.ref,
        total: data.total,
        paid: data.paid_amount,
        rest: data.rest,
      });
    }
    lastErr = error?.message ?? "insert_failed";
    // 23505 = ref مكرر → نحاول تاني برقم جديد
    if (error?.code !== "23505") break;
  }

  return fail(500, "insert_failed", { detail: lastErr });
});
