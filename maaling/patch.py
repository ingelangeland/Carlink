import re
def sub(p,a,c):
    t=open(p,encoding='utf-8',newline='').read().replace('\r\n','\n');assert t.count(a)==1,(p,a,t.count(a));open(p,'w',encoding='utf-8',newline='\n').write(t.replace(a,c))
C='core/src/main/java/no/carlink/';L='launcher/src/main/java/no/carlink/'
sub(C+'MediaListener.kt','MAPS_PKG = "com.google.android.apps.maps"','MAPS_PKG = "no.carlink.navtest"\n        @JvmStatic var dropRemoved = false')
sub(C+'MediaListener.kt','        runCatching { Hub.onNotif?.invoke(sbn, false) }\n','        if (dropRemoved) { android.util.Log.i("NAVSTATE", "removal dropped"); return }\n        runCatching { Hub.onNotif?.invoke(sbn, false) }\n')
sub(L+'NavBoxView.kt','        visibility = if (n == null) GONE else VISIBLE\n','        android.util.Log.i("NAVSTATE", if (n == null) "GONE" else "SHOWN ${n.title}")\n        visibility = if (n == null) GONE else VISIBLE\n')
sub(L+'RecentsPanel.kt','    private fun closeAllApps() {','    fun demoClose(pkg: String) { val t = tasks.find { it.pkg == pkg }; android.util.Log.i("NAVSTATE", "close $pkg found=${t != null}"); t?.let { closeApp(it) } }\n\n    private fun closeAllApps() {')
sub(L+'ReceiverActivity.kt','        val show = i.getStringExtra("show") ?: return\n','        if (i.hasExtra("drop")) MediaListener.dropRemoved = i.getBooleanExtra("drop", false)\n        i.getStringExtra("closepkg")?.let { p -> window.decorView.postDelayed({ recents.demoClose(p) }, 5000) }\n        if (i.hasExtra("link")) LinkService.startReceiver(this, force = true)\n        val show = i.getStringExtra("show") ?: return\n')
p=L+'Root.kt';t=open(p,encoding='utf-8').read().replace('\r\n','\n')
a=t.index('        val p = ProcessBuilder');b=t.index('    }.logFail("root command")')
t=t[:a]+'''        java.net.Socket("127.0.0.1", 5599).use { s ->
            s.soTimeout = (timeoutS * 1000).toInt() + 5000
            s.getOutputStream().write((script + "\\n__END__\\n").toByteArray())
            s.getInputStream().bufferedReader().readText()
        }
'''+t[b:]
open(p,'w',encoding='utf-8',newline='\n').write(t)

sub(C+'LinkService.kt','runCatching { packageManager.getPackageInfo("no.carlink.sender", 0) }.isSuccess) candidates','true) candidates')
sub(L+'DemoFeeder.kt','Hub.remoteNav.value = if (!showNav) null else if (longNav)','if (showNav) Hub.remoteNav.value = if (longNav)')
