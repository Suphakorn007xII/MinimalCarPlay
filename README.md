# Minimal CarPlay 0.2.0

Android Home launcher for landscape head units (Android 8+, target Android 13).
The native Java app in `app/` runs without the HTML prototype, Node, or a PC.

## ทดลองติดตั้งบน TQ9

1. จอดรถก่อนทดสอบ จดชื่อ Launcher เดิมไว้ และอย่าปิดหรือลบแอประบบเดิม
2. ดาวน์โหลด `MinimalCarPlay-v0.2.0.apk` จาก [GitHub Releases](https://github.com/Suphakorn007xII/MinimalCarPlay/releases) เมื่อเผยแพร่แล้ว หรือใช้ไฟล์จาก `build/` ติดตั้งทับรุ่นเดิมได้หากใช้ลายเซ็นเดียวกัน ไม่ต้องถอนแอปเดิม
3. เปิด **Minimal CarPlay** จากรายการแอปก่อน ยังไม่ต้องตั้งเป็น Home ทดสอบทั้งเสียงสื่อ ปุ่ม Home ของรถ กล้องถอย และการกลับจากโหมดพัก
4. กดค้างบนปุ่มด้านล่างเพื่อเลือกแอปจริง เช่น ZLink/TLink หรือกล้อง 360° หากเปลี่ยน Home หรือ Apps ให้กดค้างอีกครั้งแล้วเลือก **คืนค่าเดิม** หรือใช้ **ตั้งค่า → เมนูลัด**
5. ไปที่ **ตั้งค่า → หน้าจอหลัก → ซ้าย / ขวา** เลือก Spotify, YouTube Music, Google Maps หรือ YouTube แล้วกด Home เลือกแอปเพลงพร้อมกันได้หนึ่งตัว กดค้างที่ชื่อแอปเพลงเพื่อเปลี่ยนได้ แตะ **ตำแหน่งรถ** เพื่อขอ GPS ก่อนรับตำแหน่งแผนที่จะแสดงกรุงเทพฯ แตะ **Google Maps ↗** เพื่อเปิดแอปนำทางจริง
6. เปิดแอปเพลงและเริ่มเล่นก่อน หากต้องการปกเพลงและแถบเลื่อน ให้เลือก **ตั้งค่า → ระบบรถ → อนุญาตข้อมูลเพลง** สิทธิ์นี้ให้เข้าถึงการแจ้งเตือนทั้งเครื่อง ใช้เฉพาะเมื่อยอมรับได้ แอปใช้เพื่อเรียก MediaSession ไม่ได้บันทึกข้อความแจ้งเตือน
7. เมื่อพร้อม เลือก **ตั้งค่า → ระบบรถ → ตั้งเป็นแอปหน้าหลัก** และยืนยันใน Android ถ้าระบบอนุญาต
8. ย้อนกลับที่ **ระบบรถ → เปลี่ยน Launcher เริ่มต้น** หรือ Android Settings → Apps → Default apps → Home app แล้วเลือก Launcher เดิม

## อัปเดตและนำเข้าคีย์

- จาก v0.1.0 ต้องติดตั้ง v0.2.0 เองครั้งแรก รุ่นถัดไปใช้ **ตั้งค่า → อัปเดต → ตรวจสอบเวอร์ชันใหม่** ตรวจ 30 รายการล่าสุดจาก GitHub รวมรุ่นทดสอบ ไม่ดาวน์โหลดจนกว่าจะกดยืนยัน ระบบตรวจ SHA-256, ชื่อแพ็กเกจ, รุ่นและลายเซ็นก่อนส่งให้ Android ยืนยันการติดตั้ง อาจต้องอนุญาตให้ Minimal CarPlay ติดตั้งแอปจากแหล่งนี้
- ผู้เผยแพร่ต้องใช้ tag `vX.Y.Z`, ไฟล์ `MinimalCarPlay-vX.Y.Z.apk`, `versionName` ตรงกับ tag ที่ไม่มี `v`, `versionCode` เพิ่มขึ้น และใช้กุญแจเซ็นเดิม
- ไม่ต้องพิมพ์คีย์บนจอรถ: เตรียมไฟล์ `gemini.txt` ส่วนตัวขนาดไม่เกิน 16 KB มีคีย์บรรทัดเดียวหรือ `GEMINI_API_KEY=...` จากนั้นเลือก **ตั้งค่า → ผู้ช่วยเสียง → นำเข้า Gemini API Key จากไฟล์** เลือกไฟล์จากเครื่องหรือผู้ให้บริการที่ปรากฏในตัวเลือกไฟล์ Android เช่น Drive ไม่ต้องแชร์ลิงก์สาธารณะหรืออัปโหลดไฟล์คีย์ไป GitHub

## ขอบเขต

- จอแบ่ง 40:60 และ 50:50 เป็นพื้นที่แสดงแผนที่ OpenStreetMap และตัวควบคุมเพลงของ Launcher ไม่ใช่การฝังหน้าต่างแอปอื่น Maps, Spotify, YouTube และแอปของรถเปิดแยก เมื่อเปิดแอปอื่นแถบด้านล่างจะไม่ติดตามไปด้วย
- ปุ่มเสียงใช้ Android `STREAM_MUSIC` ไม่ได้สั่ง MCU/DSP โดยตรง ความสว่างเป็นค่าของหน้าต่าง Launcher เท่านั้น ระบบที่ผู้ผลิตล็อก Home หรือควบคุมการตื่นจาก sleep อาจไม่กลับเข้า Launcher โดยอัตโนมัติ
- แผนที่ใช้ไทล์ออนไลน์จาก OpenStreetMap ตามพื้นที่ที่เปิดดู มีแคชภายในแอป ไม่ใช่แผนที่ออฟไลน์หรือระบบนำทางเลี้ยวต่อเลี้ยว
- ไมค์ใช้บริการรู้จำเสียงภาษาไทยของ Android ซึ่งอาจส่งเสียงไปประมวลผลออนไลน์ ถ้าไม่มีบริการให้แตะแป้นพิมพ์ ลอง “เปิดแผนที่”, “นำทางไปสยาม”, “เปิดเพลง Bodyslam”, “พักเพลง”, “เพิ่มเสียง 2 ระดับ”, “ลดแสงเหลือ 30%” การเล่นผลการค้นหาขึ้นอยู่กับแอปเพลงที่เลือกและบัญชี
- Gemini เป็นตัวเลือก ปิดโดยปริยาย ที่ **ตั้งค่า → ผู้ช่วยเสียง → Gemini API** ใส่คีย์สำหรับใช้งานส่วนตัวบนเครื่องที่ไว้ใจ คีย์ถูกเข้ารหัสด้วย Android Keystore ไม่อ่าน `.env` ไม่ต้องใช้เซิร์ฟเวอร์ในคอมพิวเตอร์ เมื่อเปิดใช้จะส่งเฉพาะข้อความที่คำสั่งพื้นฐานไม่รองรับไปยัง Gemini API อาจมีค่าบริการ “ตั้งคีย์แล้ว” ไม่ได้ยืนยันว่าคีย์ใช้ได้

## Build

Open the project in Android Studio with SDK 35, JDK 17 and Gradle 8.9, or run
`gradle :app:assembleDebug`. Gradle output: `app/build/outputs/apk/debug/app-debug.apk`.
The Windows `build.ps1` alternative is for the tool layout already installed in this workspace:
`.tools/java/jdk-*`, `.tools/sdk/android-35`, `.tools/bt/android-15` (Build Tools 35),
and `.tools/osm` (unpacked `org.osmdroid:osmdroid-android:6.1.20` AAR).
It writes `build/MinimalCarPlay-v0.2.0.apk`. Keep `.tools/debug.keystore` private for
subsequent test updates. Android Studio may use a different debug certificate.
This test APK is not intended for production distribution.

Map rendering: osmdroid 6.1.20 (Apache 2.0; license bundled in assets).
Map data: [© OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
