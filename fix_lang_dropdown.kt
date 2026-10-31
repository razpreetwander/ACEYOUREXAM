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
                        
                        // Grid Button
