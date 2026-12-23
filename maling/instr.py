# Midlertidig måling: legger logglinjer i NotifWindow.kt, likt for «før» og «etter». Endrer ingen oppførsel.
import sys
p=sys.argv[1]; s=open(p,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(a,s.count(a)); s=s.replace(a,b)
L='android.util.Log.i("VarselMaling", "${android.os.SystemClock.uptimeMillis()} '
r('override fun onDraw(c: Canvas) {\n','override fun onDraw(c: Canvas) {\n            '+L+'onDraw alpha=$alpha hw=${c.isHardwareAccelerated}")\n')
r('            panel.draw(c)\n','            panel.draw(c)\n            '+L+'field drawn")\n')
r('    private fun detach(v: View) {\n','    private fun detach(v: View) {\n        '+L+'detach ${v.javaClass.simpleName}")\n')
r('        val v = view; val b = back\n','        val v = view; val b = back\n        if (v != null) '+L+'remove")\n')
r('        view = box; back = b; lp = p\n','        view = box; back = b; lp = p\n        '+L+'show")\n        box.postDelayed({ val q = IntArray(2); box.getLocationOnScreen(q); '+L+'card ${q[0]} ${q[1]} ${box.width} ${box.height}") }, 600)\n')
r('val box = LinearLayout(ctx).apply {','val box = object : LinearLayout(ctx) { override fun dispatchDraw(c: Canvas) { '+L+'cardDraw alpha=$alpha hw=${c.isHardwareAccelerated}"); super.dispatchDraw(c) } }.apply {')
open(p,'w',encoding='utf-8',newline='\n').write(s)
p='launcher/src/main/java/no/carlink/ReceiverActivity.kt'; s=open(p,encoding='utf-8').read()
r('        val show = i.getStringExtra("show") ?: return\n','''        if (DemoFeeder.active && i.hasExtra("notifdemo")) window.decorView.postDelayed({
            CarNotifs.incoming.tryEmit(CarNotifs.Notif("m" + System.nanoTime(), "com.example.demo", "Snapchat", "Kari Nordmann", "Added to their story", System.currentTimeMillis()))
        }, i.getIntExtra("notifdemo", 0).toLong())
        val show = i.getStringExtra("show") ?: return
''')
open(p,'w',encoding='utf-8',newline='\n').write(s)
