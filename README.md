# Minimal CarPlay 0.1.0

Android Home launcher for landscape head units (Android 8+, target Android 13).
The native Java app in `app/` runs without the HTML prototype, Node, or a PC.

## ทดลองติดตั้งบน TQ9

1. จอดรถก่อนทดสอบ จดชื่อ Launcher เดิมไว้ และอย่าปิดหรือลบแอประบบเดิม
2. นำ `build/MinimalCarPlay-debug.apk` ใส่ USB เปิดจากตัวจัดการไฟล์บนจอรถ แล้วอนุญาตการติดตั้งจากแหล่งนี้ถ้าระบบถาม ปิดสิทธิ์นั้นหลังติดตั้ง
3. เปิด **Minimal CarPlay** จากรายการแอปก่อน ยังไม่ต้องตั้งเป็น Home ทดสอบทั้งเสียงสื่อ ปุ่ม Home ของรถ กล้องถอย และการกลับจากโหมดพัก
4. เลือก **ตั้งค่า → เมนูลัด → จับคู่แอปในเครื่องกับปุ่มลัด** เลือกแอปเดิมของเครื่อง เช่น ZLink/TLink ถ้ามี ใช้แอปเดียวกับทั้ง Android Auto และ CarPlay ได้ ปุ่มกล้องต้องมีแอปที่เปิดจากรายการแอปได้
5. แตะ **ตำแหน่งรถ** เพื่อขอ GPS เฉพาะขณะใช้งาน ก่อนรับตำแหน่งแผนที่จะแสดงกรุงเทพฯ แตะ **เปิด Maps** เพื่อเปิดแอปนำทางจริง
6. เปิดแอปเพลงและเริ่มเล่นก่อน หากต้องการปกเพลงและแถบเลื่อน ให้เลือก **ตั้งค่า → ระบบรถ → อนุญาตข้อมูลเพลง** สิทธิ์นี้ให้เข้าถึงการแจ้งเตือนทั้งเครื่อง ใช้เฉพาะเมื่อยอมรับได้ แอปใช้เพื่อเรียก MediaSession ไม่ได้บันทึกข้อความแจ้งเตือน
7. เมื่อพร้อม เลือก **ตั้งค่า → ระบบรถ → ตั้งเป็นแอปหน้าหลัก** และยืนยันใน Android ถ้าระบบอนุญาต
8. ย้อนกลับที่ **ระบบรถ → เปลี่ยน Launcher เริ่มต้น** หรือ Android Settings → Apps → Default apps → Home app แล้วเลือก Launcher เดิม

## ขอบเขต

- จอแบ่ง 40:60 และ 50:50 เป็นพื้นที่แสดงแผนที่ OpenStreetMap และตัวควบคุมเพลงของ Launcher ไม่ใช่การฝังหน้าต่างแอปอื่น Maps, Spotify, YouTube และแอปของรถเปิดแยก เมื่อเปิดแอปอื่นแถบด้านล่างจะไม่ติดตามไปด้วย
- ปุ่มเสียงใช้ Android `STREAM_MUSIC` ไม่ได้สั่ง MCU/DSP โดยตรง ความสว่างเป็นค่าของหน้าต่าง Launcher เท่านั้น ระบบที่ผู้ผลิตล็อก Home หรือควบคุมการตื่นจาก sleep อาจไม่กลับเข้า Launcher โดยอัตโนมัติ
- แผนที่ใช้ไทล์ออนไลน์จาก OpenStreetMap ตามพื้นที่ที่เปิดดู มีแคชภายในแอป ไม่ใช่แผนที่ออฟไลน์หรือระบบนำทางเลี้ยวต่อเลี้ยว
- ไมค์ใช้บริการรู้จำเสียงภาษาไทยของ Android ซึ่งอาจส่งเสียงไปประมวลผลออนไลน์ ถ้าไม่มีบริการให้แตะแป้นพิมพ์ ลอง “เปิดแผนที่”, “นำทางไปสยาม”, “เปิดเพลง Bodyslam”, “พักเพลง”, “เพิ่มเสียง 2 ระดับ”, “ลดแสงเหลือ 30%” การเล่นผลการค้นหาขึ้นอยู่กับ Spotify และบัญชี
- Gemini เป็นตัวเลือก ปิดโดยปริยาย ที่ **ตั้งค่า → ผู้ช่วยเสียง → Gemini API** ใส่คีย์สำหรับใช้งานส่วนตัวบนเครื่องที่ไว้ใจ คีย์ถูกเข้ารหัสด้วย Android Keystore ไม่อ่าน `.env` ไม่ต้องใช้เซิร์ฟเวอร์ในคอมพิวเตอร์ เมื่อเปิดใช้จะส่งเฉพาะข้อความที่คำสั่งพื้นฐานไม่รองรับไปยัง Gemini API อาจมีค่าบริการ “ตั้งคีย์แล้ว” ไม่ได้ยืนยันว่าคีย์ใช้ได้

## Build

Open the project in Android Studio with SDK 35, JDK 17 and Gradle 8.9, or run
`gradle :app:assembleDebug`. Gradle output: `app/build/outputs/apk/debug/app-debug.apk`.
The Windows `build.ps1` alternative is for the tool layout already installed in this workspace:
`.tools/java/jdk-*`, `.tools/sdk/android-35`, `.tools/bt/android-15` (Build Tools 35),
and `.tools/osm` (unpacked `org.osmdroid:osmdroid-android:6.1.20` AAR).
It writes `build/MinimalCarPlay-debug.apk`. Keep `.tools/debug.keystore` private for
subsequent test updates. Android Studio may use a different debug certificate.
This test APK is not intended for production distribution.

Map rendering: osmdroid 6.1.20 (Apache 2.0; license bundled in assets).
Map data: [© OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
