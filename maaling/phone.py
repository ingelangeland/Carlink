# Falsk telefon: styres med filen phone.cmd. up = svar paa forbindelsen og send pila, none = send «ingen», down = bryt og svar ikke
import socket,threading,time,json,select
s=socket.socket();s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1);s.bind(('127.0.0.1',47800));s.listen(8)
def cmd():
    try: return open('phone.cmd').read().strip()
    except OSError: return 'down'
def send(c,o): c.sendall((json.dumps(o)+'\n').encode())
def h(c):
    st=None;last=0
    try:
        send(c,{'t':'hello','name':'Fake phone'})
        while True:
            m=cmd()
            if m=='down': print(time.strftime('%T'),'dropped',flush=True);return
            if m!=st:
                st=m;send(c,{'t':'navinfo','none':True} if m=='none' else {'t':'navinfo','title':'PHONE 200 m','text':'x','sub':'','iconId':1});print(time.strftime('%T'),'sent',m,flush=True)
            if time.time()-last>3: last=time.time();send(c,{'t':'ping'})
            if select.select([c],[],[],0.2)[0] and not c.recv(65536): return
    except OSError as e: print(e,flush=True)
    finally: c.close()
while True:
    c,_=s.accept()
    if cmd()=='down': c.close()
    else: threading.Thread(target=h,args=(c,),daemon=True).start()
