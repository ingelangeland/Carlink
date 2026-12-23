# Midlertidig: hendelser for meldingskortet i emulatoren. Endrer ikke selve funksjonen.
D='launcher/src/main/java/no/carlink/'
def r(p,a,b):
    s=open(p,encoding='utf-8',newline='').read().replace('\r\n','\n'); assert s.count(a)==1,a; open(p,'w',encoding='utf-8',newline='').write(s.replace(a,b))
r(D+'NotifWindow.kt','        view = box; back = b; lp = p\n','''        view = box; back = b; lp = p
        box.postDelayed({ val q = IntArray(2); box.getLocationOnScreen(q); android.util.Log.i("KortTest", "card ${q[0]} ${q[1]} ${box.width} ${box.height}") }, 700)
''')
r(D+'ReceiverActivity.kt','        val show = i.getStringExtra("show") ?: return\n','''        i.getStringExtra("tilfelle")?.let { t ->
            val now = System.currentTimeMillis(); val ctx = applicationContext
            fun m(id: String, dt: Long, me: Boolean = false, conv: String = "sms:41000000", ti: String = "Mamma", f: String = "Mamma", a: String = "SMS", x: String = "Middag klokka fem") =
                org.json.JSONObject().put("id", id).put("c", conv).put("ti", ti).put("f", if (me) "" else f).put("x", x).put("at", now + dt).put("me", me).put("a", a).put("p", "410 00 000")
            fun send(live: Boolean, vararg l: org.json.JSONObject) = CarPhone.received(ctx, org.json.JSONObject().put("t", "msgs").put("live", live).put("m", org.json.JSONArray().apply { l.forEach { put(it) } }))
            android.util.Log.i("KortTest", "TILFELLE $t")
            val e = prefs().edit()
            when (t) {
                "kobler" -> { CarPhone.allowed.value = true; CarPhone.received(ctx, org.json.JSONObject().put("t", "phone").put("on", true)) }
                "ny" -> send(true, m("ny", 0))
                "samme" -> send(true, m("ny", 0))
                "historikk" -> send(true, *(1..300).map { m("h$it", -it * 600_000L) }.toTypedArray())
                "ikkelive" -> send(false, m("il", 0))
                "eget" -> send(true, m("me", 0, me = true))
                "to" -> { send(true, m("t1", 0, x = "Foerste")); window.decorView.postDelayed({ send(true, m("t2", 2000, x = "Andre")) }, 2000) }
                "ringer" -> { CarPhone.call.value = CarPhone.Call("active", "Test"); send(true, m("ri", 0)) }
                "rygger" -> { CarPhone.call.value = null; Reversing.known = true; send(true, m("ry", 0)) }
                "ferdig" -> { Reversing.known = false; CarPhone.call.value = null }
                "popupav" -> { e.putBoolean("notifPopup", false).commit(); send(true, m("pa", 0)); }
                "meldav" -> { e.putBoolean("notifPopup", true).putBoolean("phoneUiSms", false).commit(); send(true, m("ma", 0)) }
                "klokkeav" -> { e.putBoolean("phoneUiSms", true).putBoolean("notifShow", false).commit(); send(true, m("ka", 0)) }
                "gruppe" -> window.decorView.postDelayed({ send(true, m("g", 0, conv = "com.facebook.orca:Familien", ti = "Familien", f = "Pappa", a = "Messenger", x = "Kommer straks")) }, 4000)
                "aapen" -> send(true, m("aa", 0))
                "annen" -> send(true, m("an", 0, conv = "sms:90000000", ti = "Kari Nordmann", f = "Kari Nordmann"))
            }
        }
        val show = i.getStringExtra("show") ?: return
''')
