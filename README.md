# PowerPOS mobile

A native Android, fully offline point-of-sale app for the PowerPOS demo shop. It uses Java (no cross-platform wrapper, no web view), Android SQLite, and the same product-photo filename convention as the PHP and Windows apps.

**APK:** [PowerPOS-mobile-1.0.42.apk](https://github.com/powerplayx/PowerPOS-mobile/releases/latest) — Android 6.0+ (API 23), targets Android 14 (API 34).
**Version:** 1.0.42 (versionCode 10042)
**SHA-256:** `EB409A0B53BE31A4186A734B917E66E3E9859C113BF2EE257F541F67E0A17109`

## Install

1. Copy `PowerPOS-mobile-1.0.38.apk` to the phone.
2. Open it and allow **Install unknown apps** for the file manager/browser if Android asks.
3. Launch **PowerPOS mobile** and sign in with a demo account:

| Username | Password | Role |
|---|---|---|
| `admin` | `admin123` | Administrator |
| `manager` | `manager123` | Manager |
| `cashier` | `cashier123` | Cashier |

The first launch creates the local SQLite database and seeds the demo menu (28 dishes/Drinks across 7 categories) from the packaged sample photos. No internet connection is needed after installation.

## What it does

- **Light/dark theme** — switch from the login screen or the sun/moon icon in the topbar; the choice is saved.
- **Bill note** — every new order starts with **Bill #runno**; a resumed held bill shows its saved note in a large box beside **Point of Sale**. The note clears when the bill is held, sold or cleared.
- **Login** — the sign-in screen shows the installed app version.
- **Register** — two-column product grid with photos, category chips, search and barcode entry. Add an item with one tap on its **+** button or a double-tap on its picture. Supports portrait and landscape; the grid expands to 3 or 4 columns on wider screens.
- **Camera scanner** — the camera button beside the search box scans product barcodes and QR codes with the built-in camera, then adds the matching product to the order.
- **Product cards** — each card shows the picture, stock badge, price, a scannable **Code 128** barcode graphic and its number, matching the desktop register layout.
- **Product info** — tap the barcode on any product card to open a large picture, price, stock, barcode text and a scannable barcode graphic. Administrators and Managers also get an **Edit product** button.
- **Price tiers** — tap **Selling at Price 1** to switch between Price 1, 2 and 3.
- **Portrait cart** — the bottom View order button shows a cart icon and the current total.
- **Tablet two-pane** — portrait tablets from 700dp show the product grid and fixed current-order panel side by side; phones keep the bottom cart bar.
- **Landscape layout** — wide landscape screens show the PHP-style left menu, product grid and a fixed current-order panel; collapse the menu to an icon rail with the arrow or topbar menu.
- **Step colours** — Hold and Order more are blue, Print is purple, Charge is orange, Complete sale is green and Cancel is red.
- **Order log** — Administrators and Managers can review recent item removals and cleared bills in the drawer.
- **Cart** — tap a new line quantity to enter an exact amount; adding the same product again increases that line. Hold-bill quantities stay fixed. Remove lines, add a discount and see subtotal, service charge, VAT and total. Every line shows its order date and time.
- **Resumed bills** — quantities are fixed after a held bill is resumed; cashiers can still remove a line or clear the whole bill. Each removal and clear is written to the order log.
- **Added-item feedback** — the cart summary flashes when an item is added, and the new line blinks when you open the order list.
- **Hold a bill with a short note** — the note is saved with the held bill and appears in Pending bills.
- **Pending bills** — resume, inspect the note, or delete a held bill. A topbar hourglass shortcut with a count badge opens Pending bills without using the drawer. Held bills show the order time and grouped item summary.
- **Separate Order** — optional shop setting; resumed held lines keep their own order times. New duplicate products increase the existing line; **Split quantity** can create a separate line when needed.
- **Checkout** — cash, card, QR/transfer; PromptPay QR; amount received and change; optional receipt note. **Order more** is available on the cart, hold and payment pages and returns to the register with the current order intact. Cancelling a payment asks for confirmation and keeps the order in the cart.
- **Safe cancelling** — every Cancel button asks before discarding form changes, a held-order note, shop settings or a payment.
- **Product management** — search products, add a manual product, edit price/stock/category, change or remove the product photo, or delete selected products.
- **Category management** — add, rename and recolour categories; deleting a category moves products to Uncategorised and removes their stored photos.
- **Reports** — daily/7-day/30-day/month summary or any custom **From date / To date** range, with revenue, bills, items and average bill, plus **sales by day of week** in colour-coded Monday-to-Sunday bars, **famous items** in a ring chart, and a **monthly comparison** with landscape bars for the last 12 months. Payment mix, top products, daily totals and low stock follow below.
- **Customer pre-bill** — print the current order before payment from the order list or the top of Take payment; includes the uploaded shop logo, totals and PromptPay QR.
- **Shop image / logo** — choose a PNG/JPG from Shop settings; the preview updates immediately and the image replaces the default mark on receipts and pre-bills.
- **Receipt** — choose **80 mm thermal** or **A4 sheet** in the receipt window (remembered between receipts); the preview and print layout follow the choice. A4 uses an invoice layout with logo/shop header, receipt block, item table (qty, unit price, amount), totals, note, PromptPay QR and footer, and long bills continue on more pages. Both layouts support Android printing and a matching text copy; the PromptPay QR appears at the bottom for QR/transfer sales.
- **Import photos** — select multiple JPGs or a folder tree. Each subfolder becomes a category.
- **Sales** — today's revenue/bill/held counts, recent receipts, CSV export.
- **Crash report** — if the app stops unexpectedly, the next launch shows the last crash report with Copy and Share actions instead of failing silently.
- **Update check** — at launch, the app checks the latest public GitHub release and offers a Download button when a newer version is available.
- **Shop settings** — name, address, phone, receipt header/footer, VAT %, service charge %, daily quota, currency symbol, negative-stock permission and Separate Order.
- **Upgrade / online sync** — only administrators see the **Upgrade** menu; they can copy the shop's products, categories, sales and sale lines to an online **MariaDB** or **PostgreSQL** database. The dialog checks host, database and user before connecting (and the photo upload fields when that option is on), shows a progress bar and a scrollable log, and a green check appears on the top bar after a successful sync. **Config → Save settings…** writes a portable `settings.sync` file (see [settings.sync.example](settings.sync.example)) that a customer loads with **Config → Load settings…**, so nobody retypes the connection details. After a successful sync an **Export to ZIP** button appears and packs every product photo as `store/<shop>/<category>/<barcode>_<description>_<qty>_<unit>_<p1>_<p2>_<p3>.jpg`, ready to unzip into the web store. Tables are created as `pp_*` on the server and repeat syncs update existing rows. The port fills itself from the selected engine (3306 / 5432) and can still be overridden. Connection details are remembered on the device, and the password only when **Remember password** is ticked. Photo upload uses the same PHP endpoint, `X-PowerPOS-Key` header and SHA-256 skip rule as PowerPOS win.
- **Product photos to the web server** — deploy the small PHP endpoint from the Windows project's `php-server/` folder and Upgrade can also push each product photo to `store/<shop>/<category>/<barcode>_<description>_<qty>_<unit>_<p1>_<p2>_<p3>.jpg` (`_` is the separator, the description keeps its spaces). Unchanged photos are skipped by SHA-256, and the endpoint is protected by a shared key.
- **Stock** — checkout decrements product stock and records a stock movement.

## Photo import format

```
barcode_description_qty_[unit_]price1_price2_price3.jpg
```

Examples:

```
885100100009_Thai Iced Tea_42_glass_45.00_50.00_55.00.jpg
0029_29 Basil Chicken_12_139_0_0.jpg
```

- The underscore `_` is the separator.
- The description must not contain `_`; use spaces instead.
- 6 fields = no unit; 7 fields = include a unit (`glass`, `plate`, `piece`, …).
- Only `.jpg` / `.jpeg` are accepted.
- In a folder import, the first subfolder name becomes the category, e.g. `Drinks/…jpg` → **Drinks**.
- Existing barcode + description is updated; a new one is created.
- “Set stock qty from the filename” controls whether the quantity in the filename overwrites current stock.

## Data

The database and imported images live in the app's private storage:

```
/data/data/com.powerpos.mobile/databases/powerpos.db
/data/data/com.powerpos.mobile/files/products/
```

Android backup may include them if device backup is enabled. Uninstalling the app removes its private data.

## Build from source

The project is plain Java and framework widgets — no AndroidX, Gradle plugin, or third-party runtime libraries. The APK was built with JDK 17 and Android SDK 34. In this workspace they live under `toolchain/` (`toolchain/jdk17` and `toolchain/android-sdk`); if you copy the source elsewhere, install those under the same paths or update the paths at the top of `build-apk.ps1`.

```powershell
cd PowerPOS-Mobile
powershell -ExecutionPolicy Bypass -File build-apk.ps1
```

The script:

1. compiles resources with `aapt2`,
2. compiles the Java sources with `javac`,
3. dexes with `d8`,
4. packages `classes.dex`, assets and resources,
5. aligns and signs the APK with `powerpos.keystore`.

Output: `PowerPOS-mobile-<version>.apk`.

If you open the project in Android Studio, point it at the same SDK and use `src` as the source set (there is no Gradle module in this package).

## Source layout

```
AndroidManifest.xml
res/values/…                 theme and app name
res/drawable/ic_launcher.png
assets/Sarabun-*.ttf         UI font
assets/seed.zip              UTF-8 demo menu (28 JPGs)
src/com/powerpos/mobile/
  MainActivity.java          login, register, drawer, pickers
  Repo.java                  SQLite schema, seed, hold, checkout, import
  Models.java                shop/user/category/product/cart/sale models
  ImageParser.java           the PHP-compatible filename parser
  Totals.java                money, quantity, discount/VAT totals
  Theme.java                 colours, fonts, rounded drawables
  ProductAdapter.java        product grid and image loading
  CartDialog.java            cart, quantities, discount, hold/charge
  HoldDialog.java            short-note hold dialog
  PendingDialog.java         resume/delete held bills
  CheckoutDialog.java        payment and change
  ReceiptDialog.java         receipt preview, paper choice, PDF print, text copy
  ReceiptRenderer.java       80 mm receipt drawing and text copies
  A4ReceiptRenderer.java     A4 invoice layout with multi-page printing
  ReceiptPaperStyle.java     remembered 80 mm / A4 paper choice
  SalesDialog.java           day stats, recent sales, CSV
  ReportsDialog.java         period filters, report cards and charts
  ReportData.java            weekday, famous-item and month data helpers
  ReportCharts.java          weekday bars, famous-item ring and monthly bars
  ImportDialog.java          multi-file and folder import
  SettingsDialog.java        shop settings
  OnlineSync.java            pp_* schema and upserts for MariaDB/PostgreSQL
  SyncDialog.java            Upgrade screen (connection, photo upload, config, ZIP)
  MySqlWire.java             minimal MariaDB/MySQL protocol client
  PostgresWire.java          minimal PostgreSQL v3 protocol client
  SyncConfigFile.java        settings.sync build/parse
  SyncStatus.java            last successful sync for the top-bar check
  WebImageUploader.java      product photo upload to php-server/upload.php
  StoreZipExporter.java      synced product photos as a ZIP
  TreeUtil.java              SAF folder traversal
tests/MobileSelfTest.java    parser, demo ZIP and totals checks
tests/SyncSelfTest.java      settings.sync, SQL quoting, filenames and ZIP checks
tests/ReceiptSelfTest.java   80 mm and A4 receipt text copies
tests/ReportSelfTest.java    weekday, famous-item and chart-label checks
build-apk.ps1                reproducible APK build
powerpos.keystore            debug signing key for updates
```

## Notes / limits

- One local shop per installation. Online sync is a one-way push to an existing MariaDB/PostgreSQL database (plus the optional PHP photo endpoint); it is not a pull sync-back, a merge between devices, email receipt, shop administration or a shared live database.
- Sync connection details are kept in the app's private preferences (the password only when **Remember password** is ticked). A saved `settings.sync` file and the exported photo upload key are plain text, so share them over a trusted channel. The photo upload accepts `http://` for local/LAN endpoints as well as `https://`; use HTTPS for internet-facing servers.
- To reach a database on the network, the phone must be able to reach the server's MariaDB/PostgreSQL port (3306 / 5432).
- Printing uses Android's print framework. On an 80 mm thermal printer, select the 80 mm paper size in the Android print dialog; direct ESC/POS/Bluetooth printing is not included.
- Photos are imported from the system document picker; camera capture is not included.
- The APK is signed with the included debug keystore. For Play Store distribution, replace it with your release keystore.
