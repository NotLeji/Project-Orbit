#!/usr/bin/env python3
"""
BBS Orbit Lip Sync - Whisper worker using faster-whisper.
Supports environment checks, model pre-download, and multilingual word-timestamp transcription.
"""

import argparse
import json
import os
import sys

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8")


def emit_progress(pct):
    clamped = max(0, min(100, int(pct)))
    print(f"PROGRESS:{clamped}", file=sys.stderr, flush=True)


def check_environment():
    try:
        import faster_whisper  # noqa: F401
        print("OK")
        return 0
    except ImportError as exc:
        print(f"ERROR: faster-whisper not installed ({exc})", file=sys.stderr)
        return 2


def load_model(args, device, compute_type):
    from faster_whisper import WhisperModel

    kwargs = {}
    is_local_dir = os.path.isdir(args.model)

    if args.local_files_only or is_local_dir:
        kwargs["local_files_only"] = True
    elif args.download_root:
        os.makedirs(args.download_root, exist_ok=True)
        kwargs["download_root"] = args.download_root

    try:
        return WhisperModel(args.model, device=device, compute_type=compute_type, **kwargs), device
    except Exception:
        try:
            return WhisperModel(args.model, device="cpu", compute_type="int8", **kwargs), "cpu"
        except Exception as exc:
            print(f"ERROR loading model '{args.model}': {exc}", file=sys.stderr)
            sys.exit(3)


def download_model(args):
    try:
        import faster_whisper  # noqa: F401
    except ImportError as exc:
        print(f"ERROR: faster-whisper not installed ({exc})", file=sys.stderr)
        sys.exit(2)

    emit_progress(5)
    load_model(args, "cpu", "int8")
    emit_progress(100)
    print(json.dumps({"downloaded": args.model}))


def run_transcribe(model, audio_path, lang):
    segments, info = model.transcribe(
        audio_path,
        language=lang,
        word_timestamps=True,
        vad_filter=True,
    )

    duration = getattr(info, "duration", 0.0) or 0.0
    detected = getattr(info, "language", "") or (lang or "")
    words = []

    for segment in segments:
        if duration > 0.0 and hasattr(segment, "end"):
            pct = 10 + int((float(segment.end) / float(duration)) * 88.0)
            emit_progress(min(98, max(10, pct)))

        if hasattr(segment, "words") and segment.words:
            for w in segment.words:
                word_text = w.word.strip(" \t\n\r.,?!;:\"'()-")
                if word_text and w.end > w.start:
                    words.append({
                        "word": word_text,
                        "start": round(float(w.start), 3),
                        "end": round(float(w.end), 3),
                    })

    return detected, words


def transcribe(args):
    try:
        import faster_whisper  # noqa: F401
    except ImportError as exc:
        print(f"ERROR: faster-whisper not installed ({exc})", file=sys.stderr)
        sys.exit(2)

    emit_progress(5)
    model, active_device = load_model(args, args.device, args.compute_type)
    emit_progress(10)

    lang = None if not args.language or args.language == "auto" else args.language

    try:
        detected, words = run_transcribe(model, args.audio, lang)
    except Exception as exc:
        if active_device != "cpu":
            try:
                model, _ = load_model(args, "cpu", "int8")
                detected, words = run_transcribe(model, args.audio, lang)
            except Exception as cpu_exc:
                print(f"ERROR transcribing audio: {cpu_exc}", file=sys.stderr)
                sys.exit(4)
        else:
            print(f"ERROR transcribing audio: {exc}", file=sys.stderr)
            sys.exit(4)

    emit_progress(100)
    print(json.dumps({"language": detected, "result": words}, ensure_ascii=False))


def main():
    parser = argparse.ArgumentParser(description="Transcribe audio with faster-whisper")
    parser.add_argument("--check", action="store_true", help="Check if faster-whisper is available")
    parser.add_argument("--download", action="store_true", help="Pre-download CTranslate2 model")
    parser.add_argument("--audio", type=str, help="Path to input 16kHz mono WAV file")
    parser.add_argument("--model", type=str, default="base", help="Whisper model name or path")
    parser.add_argument("--language", type=str, default="", help="Language code or empty/auto for auto-detect")
    parser.add_argument("--download_root", type=str, default="", help="Directory for cached CTranslate2 models")
    parser.add_argument("--local_files_only", action="store_true", help="Load model strictly from local directory")
    parser.add_argument("--device", type=str, default="auto", help="Device (auto, cpu, cuda)")
    parser.add_argument("--compute_type", type=str, default="default", help="Compute type (default, int8, float16)")

    args = parser.parse_args()

    if args.check:
        sys.exit(check_environment())

    if args.download:
        download_model(args)
        sys.exit(0)

    if not args.audio:
        parser.error("--audio is required when not using --check or --download")

    transcribe(args)


if __name__ == "__main__":
    main()
