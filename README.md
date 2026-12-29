# BashGram

Instagram za Galaxy Watch Ultra. Radi samostalno na satu, bez telefona.
Nezvanična aplikacija: prikazuje instagram.com kroz ugrađeni GeckoView (Firefox) jer Wear OS nema WebView.

## Pokreti

| Pokret | Radnja |
| --- | --- |
| Otvaranje aplikacije | Prvo poruke, a iznad njih obavijesti, profil i meni |
| Prst ulijevo | Poruke > početna > Reels |
| Prst udesno | Reels > početna > poruke |
| Gore / dolje, ili dodirni okvir | Skrolanje |
| Udesno u razgovoru ili na profilu | Nazad |
| Dupli dodir | Lajk (nikad ne skida lajk) |
| Dugme Nazad na objavi | Lajk, komentari, slanje |

Instagramove trake i dugmad ispod objave su skriveni, pa je feed čist.

## Dodaci

- **Brzi odgovori:** u otvorenom razgovoru dugme na dnu. Jedan dodir pošalje poruku. Svoje dodaješ u Postavkama.
- **PIN za poruke:** Meni > Postavke. Traži se pri otvaranju i nakon 60 sekundi u pozadini. Feed i Reels rade bez njega.
  Poslije pet grešaka se čeka. Zaboravljen PIN se uklanja samo uz odjavu.
- **Blokiranje reklama:** sponzorisane objave, Reels i storyji. Isključuje se u Postavkama ako nešto zapne.
- **Štednja:** na 20 % i niže video ide tek na dodir. Isključuje se u Postavkama.
- **Vanjski linkovi:** aplikacija pokaže domenu i ponudi da ih otvori na telefonu.

Na karuselu i redu sa storyjima vodoravni pokret prvo lista njihov sadržaj.

## Prva instalacija

1. Sat: Postavke > O satu > Informacije o softveru, 7 puta dodirni Verziju softvera.
2. Sat: Opcije za programere > Bežično otklanjanje grešaka > Upari novi uređaj.
3. Računar, na istom Wi-Fi-ju:

```
adb pair IP:PORT_ZA_UPARIVANJE
adb connect IP:PORT
adb install BashGram.apk
adb shell appops set com.basa.bashgram REQUEST_INSTALL_PACKAGES allow
```

Zadnja komanda dozvoljava aplikaciji da se sama ažurira.

## Ažuriranje

Pri pokretanju aplikacija provjeri zadnje izdanje na GitHubu. Ako postoji novije, pita da li da ga instalira.
Svaki push na `main` pravi novo izdanje.

## Ključ za potpisivanje

Ključ nije u repou. Stoji u Settings > Secrets and variables > Actions kao `BASHGRAM_KEY`.
Sačuvaj kopiju: bez istog ključa sat odbija ažuriranje i aplikacija se mora instalirati ispočetka.
