#!/bin/bash


# Loop over all subdirectories in the parent directory
for dir in "build"/*/ ; do
    # Check if it's a directory
    if [ -d "$dir" ]; then
        subdir=$(basename "$dir")
        echo "Running script for directory: $subdir"
        echo "source ./backend/ooc.sh -m SparsityCompressor -s $subdir"
        source ./backend/ooc.sh -m SparsityCompressor -s "$subdir"
    fi
done

