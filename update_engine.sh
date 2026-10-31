#!/bin/bash

# Define the start and end line for the block we want to replace
start_line=53
end_line=117

# Create a temporary file
temp_file=$(mktemp)

# Get lines before start_line
head -n $((start_line - 1)) app/src/main/java/com/example/data/MockTestEngine.kt > "$temp_file"

# Append the new function definition
cat patch.kt >> "$temp_file"

# Append lines after end_line
tail -n +$((end_line + 1)) app/src/main/java/com/example/data/MockTestEngine.kt >> "$temp_file"

# Replace original file
mv "$temp_file" app/src/main/java/com/example/data/MockTestEngine.kt

# Insert imports
sed -i '1s/^/import com.google.firebase.Firebase\nimport com.google.firebase.firestore.firestore\nimport com.google.firebase.firestore.DocumentSnapshot\n/' app/src/main/java/com/example/data/MockTestEngine.kt

