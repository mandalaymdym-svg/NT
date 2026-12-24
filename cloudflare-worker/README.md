# NT Recap — Cloudflare Worker Relay Setup (VPN မပါဘဲ သုံးရန်)

ဒီ Cloudflare Worker က **Gemini**, **Groq**, **AssemblyAI** API request တွေကိုသာ လုံခြုံစွာ တဆင့်လွှဲပို့ပေးပါတယ်။ API Key တွေကို Worker ထဲမှာ မသိမ်းထားဘဲ သုံးစွဲသူရဲ့ ဖုန်းထဲက Key ကိုသာ forward လုပ်ပေးပါတယ်။

## ၁။ Cloudflare Dashboard ကနေ အလွယ်ဆုံး Deploy လုပ်နည်း (အခမဲ့)
1. [https://dash.cloudflare.com](https://dash.cloudflare.com) မှာ အခမဲ့ အကောင့်ဖွင့်/ဝင်ပါ။
2. ဘယ်ဘက် menu မှ **Workers & Pages** → **Create** → **Create Worker** ကို နှိပ်ပါ။
3. အမည်တစ်ခုပေးပြီး (ဥပမာ `nt-recap-relay`) **Deploy** နှိပ်ပါ။
4. **Edit code** ကို နှိပ်ပြီး မူရင်းကုဒ်အားလုံးကို ဖျက်ကာ `worker.js` ထဲက ကုဒ်အားလုံးကို Paste လုပ်ပါ။
5. **Deploy** ပြန်နှိပ်ပါ။
6. ရလာတဲ့ URL (ဥပမာ `https://nt-recap-relay.<your-name>.workers.dev`) ကို Copy ကူးပါ။

## ၂။ NT Recap App ထဲမှာ ထည့်သုံးနည်း
1. App ထဲက **Settings** → **API Key** tab ကို ဖွင့်ပါ။
2. **Cloudflare Worker URL (No-VPN Relay)** အကွက်မှာ Copy ကူးထားတဲ့ `https://...workers.dev` URL ကို ထည့်ပါ။
3. **Save** → **Test** နှိပ်ပြီး `ချိတ်ဆက်ပြီး • အသင့်ဖြစ်ပါပြီ` ပေါ်လာရင် VPN မချိတ်ဘဲ Gemini / Groq / AssemblyAI တို့ကို တိုက်ရိုက်သုံးနိုင်ပါပြီ။

> မှတ်ချက် — အချို့ region များတွင် Cloudflare Worker သည် အနီးဆုံး PoP (ဥပမာ Singapore) မှ ချိတ်ဆက်ပေးသဖြင့် VPN မပါဘဲ အလုပ်လုပ်ပါသည်။ မူရင်း API Key များ မထည့်ဘဲ အသုံးပြု၍မရပါ။

## ၃။ GitHub မှ Auto-Deploy လုပ်နည်း (Cloudflare Workers Builds)
- Repo root တွင် `wrangler.toml` ကို `main = "cloudflare-worker/worker.js"` ဖြင့် ထည့်ထားပြီးဖြစ်သဖြင့် Cloudflare Build Settings တွင် **Deploy command:** `npx wrangler deploy` အတိုင်း တိုက်ရိုက် အလုပ်လုပ်ပါမည်။
- သို့မဟုတ် **Settings → Builds → Root directory** ကို `cloudflare-worker` ဟု သတ်မှတ်၍လည်း Deploy လုပ်နိုင်ပါသည်။

## ၄။ Wrangler CLI နဲ့ Deploy လုပ်လိုပါက (Optional)
```bash
cd cloudflare-worker
npx wrangler login
npx wrangler deploy
```
