import re,sys
v,t,g=sys.argv[1:]; L=open(f'lab-ut/{v}-{t}-{g}.txt',errors='ignore').read().splitlines()
y=[(int(m[1])*60+float(m[2]),int(m[3])) for l in L if (m:=re.search(r'\d\d:(\d\d):([\d.]+) .*LAB.*: Y (\d+)',l))]
y=[p for p in y if not(p[1]==25000)]; w=[abs(b[1]-a[1]) for a,b in zip([(0,25000)]+y,y)]
# lengste tid lista sto stille mens det ble rullet
st=max([b[0]-a[0] for a,b in zip(y,y[1:])] or [0])
n=lambda s:sum(s in l for l in L); logg=[l.split('joystick: ')[1] for l in L if 'joystick: scroll' in l]
print(f'{v:5} {t:5} #{g}: lista flyttet {sum(w)} px i alt, lengste stillstand {st:.2f} s, lyste opp {n("PRESSED")}, trykket {n("CLICK")} | {"; ".join(logg)}')
