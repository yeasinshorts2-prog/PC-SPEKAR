"""
PC Audio Server (Windows)
পিসির সাউন্ড (WASAPI loopback) ক্যাপচার করে UDP দিয়ে ফোনে পাঠায়।
"""
import socket
import sys
import threading

import numpy as np
import pyaudiowpatch as pyaudio

PORT = 5005
CHUNK_MS = 10            # প্রতি প্যাকেটে ~10ms অডিও
MAX_PACKET_BYTES = 1400  # MTU-র নিচে রাখা হয়েছে


def local_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        return s.getsockname()[0]
    except OSError:
        try:
            return socket.gethostbyname(socket.gethostname())
        except OSError:
            return "?"
    finally:
        s.close()


def find_loopback(p):
    wasapi = p.get_host_api_info_by_type(pyaudio.paWASAPI)
    spk = p.get_device_info_by_index(wasapi["defaultOutputDevice"])
    if spk.get("isLoopbackDevice"):
        return spk
    for lb in p.get_loopback_device_info_generator():
        if spk["name"] in lb["name"]:
            return lb
    raise RuntimeError("Loopback ডিভাইস পাওয়া যায়নি")


def main():
    p = pyaudio.PyAudio()
    dev = find_loopback(p)
    rate = int(dev["defaultSampleRate"])
    src_ch = int(dev["maxInputChannels"])
    out_ch = 1 if src_ch == 1 else 2
    frames = min(rate * CHUNK_MS // 1000, MAX_PACKET_BYTES // (out_ch * 2))

    print(f"ডিভাইস : {dev['name']}")
    print(f"ফরম্যাট: {rate} Hz, {src_ch}ch -> {out_ch}ch")

    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    if hasattr(socket, "SIO_UDP_CONNRESET"):
        sock.ioctl(socket.SIO_UDP_CONNRESET, False)
    sock.bind(("0.0.0.0", PORT))

    state = {"client": None}

    def control():
        while True:
            try:
                data, addr = sock.recvfrom(64)
            except OSError:
                state["client"] = None
                continue
            msg = data.decode(errors="ignore")
            if msg == "hi":
                state["client"] = addr
                sock.sendto(f"{rate},{out_ch}".encode(), addr)
                print("ফোন কানেক্টেড:", addr[0])
            elif msg == "bye" and addr == state["client"]:
                state["client"] = None
                print("ফোন ডিসকানেক্টেড")

    threading.Thread(target=control, daemon=True).start()

    print()
    print("=" * 50)
    print(f" ফোনের অ্যাপে এই আইপি দিন:  {local_ip()}")
    print("=" * 50)
    print("অপেক্ষা করছি... (বন্ধ করতে Ctrl+C)")

    stream = p.open(
        format=pyaudio.paInt16,
        channels=src_ch,
        rate=rate,
        input=True,
        input_device_index=dev["index"],
        frames_per_buffer=frames,
    )

    while True:
        data = stream.read(frames, exception_on_overflow=False)
        if src_ch > 2:
            arr = np.frombuffer(data, dtype=np.int16).reshape(-1, src_ch)[:, :2]
            data = arr.tobytes()
        client = state["client"]
        if client:
            try:
                sock.sendto(data, client)
            except OSError:
                state["client"] = None


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
    except Exception as e:
        print("এরর:", e)
        input("Enter চাপুন...")
        sys.exit(1)
