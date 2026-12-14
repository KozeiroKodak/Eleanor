import pathlib,sys
PREFIXES=("brain/native/","brain/whisper/","tests/brain_eval/","android/app/src/main/java/","android/app/src/test/","supabase/functions/gemini-chat/","scripts/")
EXACT={"modules/content.json","brain/models.json",".github/workflows/brain-eval.yml","android/app/build.gradle","config/project.json","tests/test_foundation.py","tests/test_ota_express_protection.py","tests/test_brain_quality.py"}
def sensitive(path):
    return path in EXACT or path.startswith(PREFIXES)
if __name__=="__main__":
    sys.exit(0 if any(map(sensitive,pathlib.Path(sys.argv[1]).read_text().splitlines())) else 1)
