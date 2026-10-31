    var selectedYear by remember { mutableStateOf<String?>(null) }
    
    androidx.activity.compose.BackHandler {
        if (selectedSubject != null) selectedSubject = null
        else if (selectedYear != null) selectedYear = null
        else onBack()
    }

    Scaffold(
