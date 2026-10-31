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
