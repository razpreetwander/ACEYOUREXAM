                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Language Toggle
                        if (c.languages.size > 1) {
                            TextButton(onClick = { 
                                val currentIndex = c.languages.indexOf(s.currentLanguage)
                                val nextIndex = if (currentIndex != -1 && currentIndex + 1 < c.languages.size) currentIndex + 1 else 0
                                engine.setLanguage(c.languages[nextIndex])
                            }) {
                                Text(s.currentLanguage.take(2).uppercase(), fontWeight = FontWeight.Bold, color = AceGreenDark)
                            }
                        }
                        
                        // Grid Button
