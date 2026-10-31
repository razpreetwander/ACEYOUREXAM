import re

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

# I will find everything after `    } // End of GridSheet content` (or similar)
# Let's just find the end of the file from `Spacer(modifier = Modifier.height(16.dp))` and replace it.

text = re.sub(r'        Spacer\(modifier = Modifier\.height\(16\.dp\)\)\n    \}\n\}.*', r'''        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text, fontSize = 12.sp, color = AceTextDark)
    }
}
''', text, flags=re.DOTALL)

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "w") as f:
    f.write(text)

