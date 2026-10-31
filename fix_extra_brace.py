with open("app/src/main/java/com/example/data/MockTestEngine.kt", "r") as f:
    text = f.read()

text = text.replace('                }\n                }\n                \n                langs = langs + textMap.keys', '                langs = langs + textMap.keys')

with open("app/src/main/java/com/example/data/MockTestEngine.kt", "w") as f:
    f.write(text)
