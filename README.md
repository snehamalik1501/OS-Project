# 📱 Ransomware Detector Android App

## 🚀 Overview

This project is an **Android-based ransomware detection system** designed to monitor suspicious activities, analyze behavior patterns, and simulate detection mechanisms for ransomware-like attacks.

The app provides:

* 📊 Real-time monitoring interface
* 🛡️ Detection algorithms for suspicious activity
* 🧪 Honeypot simulation to trap malicious behavior
* 📈 Analysis dashboard with results and attack feeds

---

## 🧠 Key Features

### 🔍 1. Monitoring System

* Tracks simulated system activities
* Identifies abnormal patterns
* Displays live detection events

### 🛡️ 2. Detection Engine

* Core logic implemented in:

  * `DetectionAlgorithm.java`
  * `DetectionEvent.java`
* Uses rule-based logic to flag potential ransomware behavior

### 🍯 3. Honeypot Module

* Simulates vulnerable resources
* Detects unauthorized access attempts
* Helps in identifying malicious intent

### 📊 4. Analysis Dashboard

* Displays detection results
* Shows attack feed logs
* Summarizes system status

### 🎨 5. UI Components

* Multiple fragments:

  * Dashboard
  * Monitor
  * Analysis
  * Honeypot
* Clean navigation using bottom navigation bar

---

## 🗂️ Project Structure

```
OS-Project-main/
│
├── app/
│   ├── src/main/
│   │   ├── java/com/example/ransomwaredetector/
│   │   │   ├── AnalysisResult.java
│   │   │   ├── DetectionAlgorithm.java
│   │   │   ├── DetectionEvent.java
│   │   │   ├── DetectionAdapter.java
│   │   │   ├── AttackFeedAdapter.java
│   │   │
│   │   ├── res/
│   │   │   ├── layout/
│   │   │   ├── drawable/
│   │   │   ├── values/
│   │   │   ├── menu/
│   │
│   │   ├── AndroidManifest.xml
│
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
├── gradlew
```

---

## ⚙️ Requirements

Make sure you have:

* ✅ Android Studio (latest version recommended)
* ✅ JDK 17 or compatible
* ✅ Gradle (comes with wrapper)
* ✅ Android SDK installed

---

## 🛠️ How to Run the Project

### 🔹 Step 1: Extract & Open

1. Extract the ZIP file
2. Open **Android Studio**
3. Click **Open Project**
4. Select the folder:

   ```
   OS-Project-main
   ```

---

### 🔹 Step 2: Sync Gradle

* Android Studio will automatically prompt:

  > "Gradle files have changed"

👉 Click **Sync Now**

---

### 🔹 Step 3: Build the Project

* Go to:

  ```
  Build → Make Project
  ```

OR press:

```
Ctrl + F9
```

---

### 🔹 Step 4: Run the App

1. Connect an Android device OR start an emulator
2. Click ▶️ **Run** button
3. Select device
4. App will launch

---

## 📱 How to Use the App

### 🏠 Dashboard

* Overview of system activity
* Quick stats and summaries

### 📡 Monitor Tab

* Start/Stop monitoring
* View live detection logs

### 🍯 Honeypot Tab

* Simulate attack scenarios
* Observe suspicious interactions

### 📊 Analysis Tab

* View processed results
* Understand detection outcomes

---

## 🧪 Detection Logic (Concept)

The app uses a **rule-based detection approach**, such as:

* Rapid file access patterns
* Unauthorized interactions with honeypot files
* Suspicious repeated actions

---

## 🔧 Customization

You can extend the project by:

* Adding ML-based detection
* Integrating real file system monitoring
* Connecting backend APIs
* Enhancing UI/UX
* Adding notifications for alerts

---

## 🐞 Troubleshooting

### ❌ Gradle Sync Failed

* Check internet connection
* Click:

  ```
  File → Sync Project with Gradle Files
  ```

### ❌ Emulator Not Working

* Enable virtualization (BIOS)
* Use a physical device instead

### ❌ App Crashes

* Check **Logcat**
* Look for runtime errors

---

## 📌 Notes

* This project is **educational/simulation-based**
* It does NOT perform real ransomware blocking at OS level
* Designed for understanding detection concepts

---

## 👨‍💻 Contributors

* Shikhar Agarwal (and team)

---

## 📜 License

This project is for academic and educational purposes.

---

## ⭐ Future Improvements

* Real-time filesystem hooks
* AI-based anomaly detection
* Cloud logging system
* Advanced threat visualization

