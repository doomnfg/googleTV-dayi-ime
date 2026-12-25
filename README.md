# googleTV-dayi-ime — 大易輸入法 for Android TV / Google TV

給 Android TV / Google TV 用的大易（三碼）輸入法，純 Java、無任何第三方相依套件，只用 `android.inputmethodservice`。

- **遙控器（D-pad）**：螢幕鍵盤，QWERTY 排列（`1234567890` / `qwertyuiop` / `asdfghjkl;` / `zxcvbnm,./`），每鍵大字顯示大易字根、小字顯示英文鍵。功能列：刪除、符號（`=`，標點）、空白、中/英、換鍵盤、清除、Enter（依欄位顯示「搜尋 / 前往 / 完成…」並送出 editor action）。最上方是字根/候選字列，用上下左右移動、OK 選字；這組碼後面不能再接其他鍵時，游標會自動跳到第一個候選字。BACK：有輸入中的碼時先清除，否則收起鍵盤。
- **實體 USB / 藍牙鍵盤**：標準大易打法，`, . / 0-9 ; a-z =` 組碼（最多 4 碼），只顯示一條候選列（不顯示整個螢幕鍵盤）。
  - 空白：送出目前反白的候選字（沒有碼時送出空白）
  - 選字鍵：`' [ ] - \` 對應第 1–5 個，`" ( ) _ |` 對應第 6–10 個
  - ← → 移動反白、Enter 送出反白字；↑ ↓ / PageUp PageDown / `=`（組碼中）翻頁
  - Backspace 刪碼、Esc 清除
  - 中/英切換：單按 Shift，或 Ctrl+Space
  - 未處理的按鍵原樣交給 App
- 組字狀態留在輸入法內部，只把選定的字用 `commitText` 送進 App（不會把字根塞進搜尋框造成 App 每打一碼就搜尋）。

## 建置

```powershell
$env:JAVA_HOME = 'C:\java\zulu17.38.21-ca-jdk17.0.5-win_x64'
$env:ANDROID_HOME = 'C:\java\Android_SDK'
.\gradlew.bat testReleaseUnitTest assembleRelease
# APK: app\build\outputs\apk\release\app-release.apk（用 debug key 簽章，僅供側載）
```

## 安裝 / 啟用 / 設為預設

```powershell
$adb = 'C:\java\Android_SDK\platform-tools\adb.exe'   # 換成你的 adb 路徑
$tv = '192.168.1.50:5555'   # 換成你電視的 IP
& $adb connect $tv
& $adb -s $tv install -r dist\googleTV-dayi-ime-0.2.apk   # 或自己建置的 APK
& $adb -s $tv shell ime enable tv.dayi.ime/.DayiImeService
& $adb -s $tv shell ime set    tv.dayi.ime/.DayiImeService
```

（剛安裝完系統可能要一兩秒才會列出新的輸入法；`ime enable` 失敗時稍等再試。）

## 用遙控器切換鍵盤

- **大易 → 其他鍵盤**：按大易鍵盤最下排的「換鍵盤」。只啟用一套其他鍵盤時直接切過去，有多套時跳出系統選單。
- **其他鍵盤 → 大易**：主畫面的「大易」圖示會打開系統的輸入法選單，選「大易」即可（TCL 鍵盤自己沒有切換鍵）。大易還沒啟用時，圖示會打開鍵盤設定。

## 用 adb 切回 TCL 原本的鍵盤

```powershell
& $adb -s $tv shell ime set com.tcl.inputmethod.international/.T_IME
```

需要的話再停用大易：`ime disable tv.dayi.ime/.DayiImeService`，或 `uninstall tv.dayi.ime`。

## 已知限制

- **YouTube（com.google.android.youtube.tv）** 的搜尋用的是 App 自己畫的注音/英文格狀鍵盤，沒有 EditText、不會呼叫系統輸入法，所以大易在 YouTube 裡用不到。SmartTube 等使用標準 EditText 的 App 可以正常使用。
- 實體鍵盤只用 `adb shell input text/keyevent`（虛擬鍵盤）模擬測過；真正接上 USB/藍牙鍵盤時，系統會隱藏螢幕鍵盤改顯示候選列，這部分尚未在實機上驗證。

## 專案結構

```
app/src/main/AndroidManifest.xml          IME service（BIND_INPUT_METHOD）
app/src/main/res/xml/method.xml           zh-TW subtype
app/src/main/java/tv/dayi/ime/
  DayiTable.java        碼表解析/查詢（字根 & 碼、候選順序 = 檔案順序）
  DayiComposer.java     組碼、翻頁、反白、選字（無 Android 相依，可單元測試）
  DayiKeyboardView.java 自繪鍵盤 / 候選列，自己管理 D-pad 游標
  DayiImeService.java   InputMethodService，按鍵分派與送字
  PickerActivity.java   主畫面圖示，打開系統輸入法選單
app/src/main/assets/dayi3.txt             大易三碼碼表（原檔照原樣附上）
app/src/test/java/tv/dayi/ime/DayiTableTest.java
third_party/dayi3/                        碼表來源與授權
```

## 授權

- 本專案程式碼：GPL-3.0（見 `LICENSE`）。
- 碼表 `dayi3.txt` 取自 [bruce-awareit/fcitx5-table-dayi3](https://github.com/bruce-awareit/fcitx5-table-dayi3)（GPL-3.0，原始檔與授權見 `third_party/dayi3/`），檔頭說明保留不變：
  > 本表格由太易資訊公司 (http://www.dayi.com) 授權，開放給使用者下載使用。
  > 使用者不得任意更改此表格中每個字的編碼規則並重新散佈，但允許改變此表格的格式以適合其他平台或輸入法軟體使用。

  本專案未更動任何字的編碼，碼表檔原樣隨 APK 附上。
