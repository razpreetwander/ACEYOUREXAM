with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

count = 0
for line_no, line in enumerate(text.split('\n')):
    for c in line:
        if c == '{': count += 1
        elif c == '}': count -= 1
    
    if count < 0:
        print(f"Negative count at line {line_no+1}: {line}")
        break
