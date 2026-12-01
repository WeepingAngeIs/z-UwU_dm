"""Compare the sound card monitor output with the exact resource resolved by Minecraft."""
from pathlib import Path
import subprocess
import wave
import numpy as np
from scipy import signal
import hashlib

out=Path("build/voices/evidence/host")
refs=out.parent/"reference-only"
lines=(out/"voices.tsv").read_text().splitlines()
assert len(lines)==11
rate=24000
def score(recorded,reference,pitch):
    best=0.0
    # OpenAL positions and filters the source. Compare several short loud passages.
    # Re-seek in the capture so startup latency and spatial filtering need no assumption.
    n=max(1,round(len(reference)/pitch))
    template=np.interp(np.arange(n)*pitch,np.arange(len(reference)),reference)
    length=min(round(.14*rate),len(template)//2)
    energy=signal.fftconvolve(recorded**2,np.ones(length),mode='valid')
    for i in np.argsort([np.linalg.norm(template[a:a+length]) for a in range(0,len(template)-length+1,length//2)])[-3:]:
        a=i*(length//2);piece=template[a:a+length]
        correlation=signal.correlate(recorded,piece,mode='valid',method='fft')
        denom=np.sqrt(np.maximum(energy,1.e-12))*max(np.linalg.norm(piece),1.e-8)
        valid=energy>np.max(energy)*.045
        best=max(best,float(np.max(np.abs(correlation[valid]/denom[valid]))))
    return best
with (out/"playback.tsv").open("w") as log:
    for row in lines:
        label,event,clip,pitch,words=row.split("\t")
        raw=out/(label+".pcm")
        pcm=np.fromfile(raw,dtype="<i2")
        assert len(pcm)>2*rate,(label,len(pcm))
        x=pcm.astype(float)/32768
        assert np.max(np.abs(x))>.017 and np.max(np.abs(x))<.999, (label,'peak',np.max(np.abs(x)))
        assert np.mean(x[:rate//3]**2)<np.mean(x**2)*.07,(label,'pre-roll')
        audio=subprocess.check_output(["ffmpeg","-loglevel","error","-i",str(refs/(label+".ogg")),"-f","f32le","-ar",str(rate),"-ac","1","-"])
        y=np.frombuffer(audio,dtype="<f4").astype(float)
        s=score(x,y,float(pitch))
        print(label,clip,words,'peak',round(np.max(abs(x)),3),'waveform match',round(s,3),flush=True)
        assert s>.58,(label,s)
        digest=hashlib.sha256(raw.read_bytes()).hexdigest()
        log.write(f"{row}\t{s:.4f}\t{digest}\n")
        with wave.open(str(out/(label+".wav")),"wb") as w:
            w.setparams((1,2,rate,0,"NONE","not compressed"));w.writeframes(pcm.tobytes())
        raw.unlink()
print("OPENAL PLAYBACK WAVEFORMS VERIFIED")
