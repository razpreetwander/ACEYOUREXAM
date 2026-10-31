import re

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

# I will find the App Bar Header and replace it completely

old_header_regex = r"        // App Bar Header.*?// Grid Button"
new_header = """        // App Bar Header
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = AceTextDark)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = c.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = AceTextDark,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = if (s.timeLeftSeconds < 300) Color(0xFFE53935) else AceTextDark, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = formatTime(s.timeLeftSeconds),
                                fontSize = 12.sp,
                                color = if (s.timeLeftSeconds < 300) Color(0xFFE53935) else AceTextDark
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Language Dropdown
                    val subjectName = c.subject.lowercase()
                    val isLanguageSubject = subjectName.contains("hindi") || subjectName.contains("punjabi") || subjectName.contains("english") || subjectName.contains("sanskrit")
                    val showLanguageSelector = c.languages.size > 1 && !isLanguageSubject
                    
                    if (showLanguageSelector) {
                        var expanded by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { expanded = true }) {
                                Text(
                                    text = s.currentLanguage.take(2).uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    color = AceGreenDark
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Select Language",
                                    tint = AceGreenDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                c.languages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang, color = AceTextDark) },
                                        onClick = {
                                            engine.setLanguage(lang)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Grid Button"""

text = re.sub(old_header_regex, new_header, text, flags=re.DOTALL)

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "w") as f:
    f.write(text)

