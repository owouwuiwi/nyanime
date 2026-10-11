"""Exercise the audio clock with a queue containing different playback speeds."""
import argparse
import ctypes as c
import math
import time


def test_clock(library, media, pitch_correction, report_only):
    mpv = c.CDLL(library)
    handle_type = c.c_void_p
    mpv.mpv_create.restype = handle_type
    mpv.mpv_set_option_string.argtypes = (handle_type, c.c_char_p, c.c_char_p)
    mpv.mpv_initialize.argtypes = (handle_type,)
    mpv.mpv_command.argtypes = (handle_type, c.POINTER(c.c_char_p))
    mpv.mpv_get_property.argtypes = (handle_type, c.c_char_p, c.c_int, c.c_void_p)
    mpv.mpv_terminate_destroy.argtypes = (handle_type,)
    mpv.mpv_terminate_destroy.restype = None
    player = mpv.mpv_create()
    assert player

    def command(*args):
        values = [value.encode() for value in args]
        assert mpv.mpv_command(player, (c.c_char_p * (len(values) + 1))(*values)) >= 0

    def prop(name):
        result = c.c_double()
        mpv_double_format = 5
        if mpv.mpv_get_property(player, name.encode(), mpv_double_format, c.byref(result)) >= 0:
            return result.value
        return math.nan

    try:
        options = {
            "config": "no",
            "terminal": "no",
            "vo": "null",
            "ao": "null",
            "audio-buffer": "0.55",
            "audio-pitch-correction": pitch_correction,
        }
        for name, value in options.items():
            assert mpv.mpv_set_option_string(player, name.encode(), value.encode()) >= 0
        assert mpv.mpv_initialize(player) >= 0
        command("loadfile", media)
        deadline = time.monotonic() + 5
        while not (prop("time-pos") > 0.75):
            assert time.monotonic() < deadline, "The test fixture must play audio and video"
            time.sleep(0.01)

        previous_audio = prop("audio-pts")
        assert math.isfinite(previous_audio)
        for speed in ("4.11", "1", "2", "1"):
            command("set", "speed", speed)
            deadline = time.monotonic() + 1.4
            peak = settled = backwards = 0
            readings = 0
            while time.monotonic() < deadline:
                drift = prop("avsync")
                audio = prop("audio-pts")
                if math.isfinite(drift) and math.isfinite(audio):
                    peak = max(peak, abs(drift))
                    if deadline - time.monotonic() < 0.25:
                        settled = max(settled, abs(drift))
                    backwards = max(backwards, previous_audio - audio)
                    previous_audio = audio
                    readings += 1
                time.sleep(0.01)
            print(f"pitch={pitch_correction} speed={speed} peak={peak:.3f}s "
                  f"settled={settled:.3f}s backwards={backwards:.3f}s", flush=True)
            assert readings > 25
            if not report_only:
                assert peak < 0.24 and settled < 0.10 and backwards < 0.07
    finally:
        mpv.mpv_terminate_destroy(player)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("libmpv")
    parser.add_argument("media", help="A constant 24 fps audio/video test fixture at least 18 seconds long")
    parser.add_argument("--report-only", action="store_true")
    args = parser.parse_args()
    for pitch_correction in ("no", "yes"):
        test_clock(args.libmpv, args.media, pitch_correction, args.report_only)
