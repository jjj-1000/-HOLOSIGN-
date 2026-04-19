import os

def check_assets():
    raw_dir = r"app\src\main\res\raw"
    if not os.path.exists(raw_dir):
        print(f"Error: Raw directory not found at {raw_dir}")
        return

    required_alphabet = list("abcdefghijklmnopqrstuvwxyz")
    required_digits = list("0123456789")
    
    existing_files = os.listdir(raw_dir)
    existing_basenames = [os.path.splitext(f)[0] for f in existing_files if f.endswith(".mp4")]

    missing_alpha = [char for char in required_alphabet if char not in existing_basenames]
    missing_digits = [digit for digit in required_digits if digit not in existing_basenames]

    print("--- Holosign Asset Check ---")
    if not missing_alpha and not missing_digits:
        print("All required A-Z and 0-9 assets are present.")
    else:
        if missing_alpha:
            print(f"Missing Alphabet Assets: {', '.join(missing_alpha)}")
        if missing_digits:
            print(f"Missing Digit Assets: {', '.join(missing_digits)}")
        
        print("\nTip: Ensure these files are placed in app/src/main/res/raw/ as .mp4 files.")

if __name__ == "__main__":
    check_assets()
