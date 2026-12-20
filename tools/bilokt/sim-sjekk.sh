# CarLink bil-økt: hvorfor virker ikke SIM/4G? BARE LESER – endrer ingenting. Kjøres som root på bilskjermen:
#   adb -s <skjerm> shell sh < tools/bilokt/sim-sjekk.sh > bilokt-resultat/sim.txt
# Ingen dumpsys mot spd/spd.Hal (CLAUDE.md).
echo "== egenskaper (radio, SIM, modem)"; getprop | grep -iE 'gsm\.|ril\.|baseband|radio|telephony|persist\.vendor\.radio|ro\.carrier|sim' | head -80
echo; echo "== innstillinger"; for k in mobile_data airplane_mode_on data_roaming preferred_network_mode multi_sim_data_call; do echo "$k=$(settings get global $k)"; done
echo; echo "== tjenester"; service list | grep -iE 'phone|isub|carrier|ims|telephony|radio' | head -20
echo; echo "== nettverkskort"; ip addr 2>/dev/null | grep -E '^[0-9]+: (rmnet|ccmni|wwan|usb)' -A3 | head -30; ls /sys/class/net
echo; echo "== USB (eget 4G-modul?)"; ls /sys/bus/usb/devices 2>/dev/null; for d in /sys/bus/usb/devices/*; do [ -f $d/product ] && echo "$(basename $d): $(cat $d/manufacturer 2>/dev/null) $(cat $d/product)"; done
echo; echo "== telefonregister"; dumpsys telephony.registry 2>/dev/null | grep -iE 'mServiceState|mDataConnectionState|mSignalStrength|mCallState|mCarrierNetworkChangeState|mDataActivity|SimState|mPhoneCapability' | head -30
echo; echo "== abonnement"; dumpsys isub 2>/dev/null | grep -iE 'sim|subId|carrier|iccid|mcc|mnc|display' | sed -E 's/(iccId=|iccid=)[0-9a-fA-F]+/\1(skjult)/g' | head -30
echo; echo "== APN valgt"; content query --uri content://telephony/carriers/preferapn 2>/dev/null | head -5
echo; echo "== modem-logg (siste)"; logcat -d -b radio -t 300 2>/dev/null | grep -iE 'sim|card|apn|attach|reg|setup.?data|fail|error' | tail -40
