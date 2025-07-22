#!/bin/sh

while test $# -gt 0; do
	case "$1" in
		-h|--help)
		echo "Not Implemented"
		;;
	-m)
		shift
		if test $# -gt 0; then
			export MODULE=$1
		else
			echo "no module specified"
			exit 1
		fi
		shift
		;;
	-s)
		shift
		if test $# -gt 0; then
			export SRCDIR=$1
		else
			echo "no source directory specified"
			exit 1
		fi
		shift
		;;
	*)
		break
		;;
	esac
done

if [ -z ${MODULE+x} ]; then
	echo "Module name is not supplied";
	exit 2
fi

if [ -z ${SRCDIR+x} ]; then
	echo "Source directory is not supplied";
	exit 2
fi

cd build

vivado -mode batch -source ../backend/script/ooc.tcl -tclargs $MODULE $SRCDIR | tee log_$MODULE.txt

cd ..
