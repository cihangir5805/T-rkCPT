TürkCPT — GitHub Pages paketi

YAYIN
1) ZIP'i aç.
2) İçindeki dosya ve klasörleri GitHub deposunun ana dizinine (root) yükle.
3) GitHub deposunda Settings > Pages bölümüne gir.
4) Build and deployment > Deploy from a branch seç.
5) Branch: main, Folder: /(root) seçip Save'e bas.
6) Yayın adresi: https://cihangir5805.github.io/T-rkCPT/

SUPABASE
- Proje URL'si ve publishable key mevcut Supabase projesiyle aynı bırakıldı.
- Auth > URL Configuration > Site URL alanına https://cihangir5805.github.io/T-rkCPT/ eklenmeli.
- Redirect URLs listesine https://cihangir5805.github.io/T-rkCPT/** eklenmeli.
- Supabase Edge Function adı: turkcpt-assistant (bu ZIP fonksiyon kaynak kodunu içermez).

NOT
- index.html, yüklenen ayrı güncel HTML dosyasından alındı; ZIP'in eski Netlify adresli index.html dosyası kullanılmadı.
- manifest ve service worker yolları GitHub Pages'in /T-rkCPT/ alt dizinine göre ayarlandı.
