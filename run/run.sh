#!/bin/sh
# Quant with java - 단일 실행 JAR 실행 스크립트 (macOS / Linux)
cd "$(dirname "$0")"
echo "Quant with java 를 시작합니다... (http://localhost:8080)"
java -jar quant-with-java.jar
