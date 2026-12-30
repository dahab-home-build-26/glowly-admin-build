# create-order (Edge Function)

طريق الكتابة الوحيد المسموح للبوت. البوت عنده مفتاح `x-bot-key` بس — مش service_role.

## النشر (محتاج توكن مشروع سوبابيز — مش موجود عندي)

```bash
supabase functions deploy create-order --no-verify-jwt --project-ref pxoipuhuzblakunyervd
supabase secrets set BOT_KEY=<سر عشوائي ٣٢ حرف على الأقل> --project-ref pxoipuhuzblakunyervd
```

`SUPABASE_URL` و `SUPABASE_SERVICE_ROLE_KEY` بيتحطوا تلقائيًا في بيئة الدالة.

`--no-verify-jwt` مقصود: البوت مش هيمسك JWT، والتحقق بيحصل بـ`x-bot-key` جوّه الدالة.

## الإندبوينت

```
POST https://pxoipuhuzblakunyervd.supabase.co/functions/v1/create-order
x-bot-key: <BOT_KEY>
content-type: application/json
```

## الطلب

```json
{
  "name": "منار",
  "phone": "+201147864577",
  "extra_phones": ["+201000000000"],
  "address": "شارع ...",
  "governorate": "القاهرة",
  "items": [{ "id": "p1", "name": "اسم المنتج", "qty": 1, "price": 450, "cost": 120 }],
  "deposit": 100,
  "source": "whatsapp",
  "notes": "تغليف هدية",
  "eye_photo_url": "https://.../eye.jpg",
  "transfer_photo_url": "https://.../transfer.jpg"
}
```

## الرد

```json
{ "ok": true, "id": "uuid", "ref": "GLW-123456", "total": 520, "paid": 100, "rest": 420 }
```

## بيرفض

- أي حقل مش في اللستة (بيرجع أسماء الحقول المرفوضة).
- أي بند فيه حقل زيادة غير `id, name, qty, price, cost`.
- method غير POST، body أكبر من 16KB، body مش JSON object.
- `x-bot-key` غلط (401) أو مش متظبط على السيرفر (500).
- `name` أقل من ٢ أو أكبر من ٨٠ حرف، `phone` مش ٨..١٥ رقم، `address` أقل من ٥ أحرف.
- `governorate` مش موجود في `shipping_zones` (بيرجع قائمة المحافظات المسموحة).
- `items` فاضية، أكثر من ٢٠ بند، `qty` مش ١..٩٩، `price` سالب.
- `deposit` أكبر من الإجمالي أو سالب.
- `source` مش واحد من whatsapp/tiktok/messenger/instagram/site.
- `notes` أطول من ٥٠٠ حرف، روابط الصور مش http(s).

## ملاحظات

- الإجمالي والمدفوع والباقي بيتحسبوا على السيرفر: الإجمالي = مجموع (سعر × عدد) + شحن المحافظة. أي `total` يبعته البوت بيترفض كحقل غير معروف.
- `product_cost` بيتحط بس لو كل البنود ليها تكلفة.
- `ref` = GLW- + ٦ أرقام، وبيتعاد لو حصل تصادم (كود 23505).
