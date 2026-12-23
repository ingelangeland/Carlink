import socket,subprocess,threading
s=socket.socket();s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1);s.bind(('127.0.0.1',5599));s.listen(8)
END=b'\n__END__\n'   # adb reverse kan ikke lukke bare den ene retningen, saa skriptet slutter med en egen linje
def h(c):
    d=b''
    while not d.endswith(END):
        x=c.recv(65536)
        if not x: break
        d+=x
    d=d.replace(END,b'\n')
    o=subprocess.run(['adb','shell','sh'],input=d+b'\nexit\n',stdout=subprocess.PIPE,stderr=subprocess.STDOUT).stdout
    print('ROOT',d[:160],len(o),flush=True)
    try: c.sendall(o)
    except OSError: pass
    finally: c.close()
while True: threading.Thread(target=h,args=(s.accept()[0],),daemon=True).start()
