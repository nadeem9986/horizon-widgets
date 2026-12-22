import os, subprocess, shutil, zipfile

build_tools = r"C:\Users\nad\AppData\Local\Android\Sdk\build-tools\34.0.0"
platform_jar = r"C:\Users\nad\AppData\Local\Android\Sdk\platforms\android-34\android.jar"
project_dir = r"C:\Users\nad\Desktop\Android\debloat\NothingWidget"
res_dir = os.path.join(project_dir, "res")
manifest_xml = os.path.join(project_dir, "AndroidManifest.xml")
obj_dir = os.path.join(project_dir, "obj")
gen_dir = os.path.join(project_dir, "gen")
keystore_path = r"C:\Users\nad\Desktop\Android\debloat\debug.keystore"

os.makedirs(obj_dir, exist_ok=True)
os.makedirs(gen_dir, exist_ok=True)

aapt2 = os.path.join(build_tools, "aapt2.exe")
d8 = os.path.join(build_tools, "d8.bat")
zipalign = os.path.join(build_tools, "zipalign.exe")
apksigner = os.path.join(build_tools, "apksigner.bat")
adb = r"C:\Users\nad\AppData\Local\Android\Sdk\platform-tools\adb.exe"

apk_unaligned = os.path.join(project_dir, "app-unaligned.apk")
apk_aligned = os.path.join(project_dir, "app-aligned.apk")
apk_final = r"C:\Users\nad\Desktop\Android\debloat\NothingTaskManager.apk"

# Step 1: aapt2 compile
print("Step 1: Compiling resources with aapt2...")
compiled_res_zip = os.path.join(project_dir, "compiled_res.zip")
res_compile = subprocess.run([aapt2, "compile", "--dir", res_dir, "-o", compiled_res_zip], capture_output=True, text=True)
print("aapt2 compile:", res_compile.stdout, res_compile.stderr)
if res_compile.returncode != 0:
    raise Exception("aapt2 compile failed")

# Step 2: aapt2 link
print("Step 2: Linking with aapt2...")
res_link = subprocess.run([
    aapt2, "link",
    "-I", platform_jar,
    "--manifest", manifest_xml,
    "-o", apk_unaligned,
    "--java", gen_dir,
    compiled_res_zip
], capture_output=True, text=True)
print("aapt2 link:", res_link.stdout, res_link.stderr)
if res_link.returncode != 0:
    raise Exception("aapt2 link failed")

# Step 3: Compile Java with javac
print("Step 3: Compiling Java files with javac...")
java_files = []
for root, _, files in os.walk(os.path.join(project_dir, "src")):
    for f in files:
        if f.endswith(".java"):
            java_files.append(os.path.join(root, f))
for root, _, files in os.walk(gen_dir):
    for f in files:
        if f.endswith(".java"):
            java_files.append(os.path.join(root, f))

res_javac = subprocess.run([
    "javac", "-source", "1.8", "-target", "1.8",
    "-cp", platform_jar,
    "-d", obj_dir
] + java_files, capture_output=True, text=True)
print("javac:", res_javac.stdout, res_javac.stderr)
if res_javac.returncode != 0:
    raise Exception("javac failed")

# Step 4: Convert classes to DEX with d8
print("Step 4: Compiling DEX with d8...")
class_files = []
for root, _, files in os.walk(obj_dir):
    for f in files:
        if f.endswith(".class"):
            class_files.append(os.path.join(root, f))

dex_dir = os.path.join(project_dir, "dex")
os.makedirs(dex_dir, exist_ok=True)
res_d8 = subprocess.run([
    d8,
    "--lib", platform_jar,
    "--output", dex_dir
] + class_files, shell=True, capture_output=True, text=True)
print("d8:", res_d8.stdout, res_d8.stderr)
if res_d8.returncode != 0:
    raise Exception("d8 failed")

# Step 5: Add classes.dex into apk_unaligned
print("Step 5: Adding classes.dex to APK...")
classes_dex = os.path.join(dex_dir, "classes.dex")
# Open zip and add classes.dex
with zipfile.ZipFile(apk_unaligned, "a") as z:
    z.write(classes_dex, "classes.dex")

# Step 6: zipalign
print("Step 6: Zipaligning APK...")
if os.path.exists(apk_aligned):
    os.remove(apk_aligned)
res_zip = subprocess.run([zipalign, "-v", "-p", "4", apk_unaligned, apk_aligned], capture_output=True, text=True)
if res_zip.returncode != 0:
    print("zipalign stderr:", res_zip.stderr)
    raise Exception("zipalign failed")

# Step 7: apksigner
print("Step 7: Signing APK with apksigner...")
res_sign = subprocess.run([
    apksigner, "sign",
    "--ks", keystore_path,
    "--ks-pass", "pass:android",
    "--key-pass", "pass:android",
    "--out", apk_final,
    apk_aligned
], shell=True, capture_output=True, text=True)
print("apksigner:", res_sign.stdout, res_sign.stderr)
if res_sign.returncode != 0:
    raise Exception("apksigner failed")

print("SUCCESS! APK built and signed at:", apk_final)
print("Size:", os.path.getsize(apk_final), "bytes")
