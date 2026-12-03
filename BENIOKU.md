# Fizik Defteri – Android uygulaması

Bu klasör, Fizik Defteri'nin Android projesidir. Derlenince telefona kurulabilen bir **APK** çıkar.
Uygulamanın kendisi `app/src/main/assets/index.html` dosyasıdır; Android tarafı onu tam ekran açar.

## Güncellemeler nasıl gelir
- Bu depoya yapılan her gönderimde GitHub yeni bir APK derler ve **Releases** bölümünde yayınlar.
  Telefondan her zaman şu bağlantıyla en son APK indirilir:
  `https://github.com/abdullahkoroglu1307-maker/fizik-defteri/releases/latest/download/FizikDefteri.apk`
- Uygulama açılırken (ve yarım saatte bir) bu depodaki `app/src/main/assets/index.html` dosyasına bakar.
  Değiştiyse indirir, üstte **"Yeni sürüm indirildi · Şimdi yenile"** şeridi çıkar. Yani sayfadaki değişiklikler için
  APK'yı yeniden kurmak gerekmez; yalnızca Android tarafı (izinler, simge, paylaşım vb.) değiştiğinde yeni APK kurulur.
- Bütün sürümler aynı anahtarla imzalanır; yeni APK eskisinin üzerine kurulur ve **veriler silinmez**.
- Sınıflar sayfasının altındaki **Uygulama** bölümünden sürüm görülür, güncelleme elle denetlenir ya da
  APK ile gelen sayfaya dönülür.

## APK'yı almanın iki yolu

### 1. GitHub ile (bilgisayara bir şey kurmadan)
1. github.com'da ücretsiz hesap açın ve **New repository** ile boş bir depo oluşturun (Private seçilebilir).
2. Depo sayfasında **uploading an existing file** bağlantısına tıklayın ve bu klasörün **içindekileri** (klasörün kendisini değil) sürükleyip bırakın, ardından **Commit changes**.
3. **Actions** sekmesine geçin. "APK derle" işi kendiliğinden başlar (yaklaşık 5 dakika).
   - İş görünmezse `.github` klasörü yüklenmemiş olabilir: Actions → **set up a workflow yourself** deyip
     `.github/workflows/apk.yml` dosyasının içeriğini yapıştırın ve kaydedin.
4. İş yeşil tik olunca üzerine tıklayın, sayfanın altındaki **Artifacts** bölümünden **FizikDefteri-apk** dosyasını indirin.
   İçinden `app-debug.apk` çıkar.

### 2. Android Studio ile
1. Android Studio'yu açın: **Open** → bu klasörü seçin. Gerekli parçaları kendisi indirir.
2. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
3. APK şurada oluşur: `app/build/outputs/apk/debug/app-debug.apk`

## Telefona kurma
1. `app-debug.apk` dosyasını telefona gönderin (WhatsApp, Drive, kablo…).
2. Dosyaya dokunun. Telefon "bilinmeyen kaynak" uyarısı verirse o uygulamaya (ör. Dosyalar, Chrome) **izin ver** deyin.
3. Play Protect "taranmamış uygulama" derse **Yine de yükle** seçeneğiyle devam edin. Uygulama Play Store'dan gelmediği için bu uyarı normaldir.

## Uygulamada neler var
- Sınıflar, öğrenciler, ders programı (Cuma saatleri ayrı), yoklama ve işlenen konu, ödevler, TYT/AYT/yazılı sonuçları ve analizleri.
- **Gemini destekli asistan**: ilk kullanımda AI düğmesi → API anahtarını gir.
- **Deneme sonuç PDF'i**: ataç düğmesiyle ekleyin ya da WhatsApp'ta/dosyalarda PDF'e uzun basıp **Paylaş → Fizik Defteri** deyin.
  Sistemdeki öğrencilerin sonuçları bulunur, Fizik sütunu vurgulu önizleme açılır.
- **PDF raporları ve yedek** telefonun **İndirilenler / Fizik Defteri** klasörüne kaydedilir.
- Geri tuşu önce açık pencereyi kapatır, sonra önceki sayfaya döner.

## Bilinmesi gerekenler
- Veriler yalnızca telefonda saklanır. **Uygulama silinirse veriler de silinir.** Sınıflar sayfasındaki **Yedek indir** düğmesini düzenli kullanın.
  Yeni telefonda **Yedekten yükle** ile geri alınır.
- AI, PDF raporu oluşturma ve Excel okuma için internet gerekir. Deneme PDF'ini okuma ve diğer her şey internetsiz de çalışır.
- Android 7.0 ve üstü gerekir.

## Teknik
- Paket adı: `com.fizikdefteri.app`, minSdk 24, targetSdk 35, Android Gradle Plugin 8.7.3, Gradle 8.14.3.
- Sayfa `https://appassets.androidplatform.net/index.html` adresinden yerel olarak sunulur; veriler bu adresin yerel deposundadır.
- İmza anahtarı `app/fizikdefteri.keystore` kişisel kullanım içindir ve depoda açık durur. Play Store'a yüklemek için ayrı, gizli bir anahtar gerekir.
- Sürüm numarası GitHub Actions çalıştırma numarasından gelir (1.0.N).
- `assets/lib/pdfjs`: Mozilla pdf.js 6.2.108 (Apache 2.0).
