package com.numericart.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import java.io.File
import java.io.FileOutputStream

object WebsiteCodeGenerator {
    fun createHtml(bitmap: Bitmap, style: NumericArtStyle = NumericArtStyle.BINARY_PORTRAIT): String {
        require(!bitmap.isRecycled) { "Create a portrait before exporting website code." }
        val output = java.io.ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) { "Could not prepare the portrait image." }
        val imageData = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        val glyphsJson = org.json.JSONObject.quote(style.glyphs)
        val styleName = style.title
        val styleKey = style.name
        val red = style.red
        val green = style.green
        val blue = style.blue
        return """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>NUMERIC ART — $styleName</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#090812;color:#fff;font:15px system-ui;min-height:100vh;display:grid;place-items:center;padding:20px}
main{width:min(100%,760px)}h1{letter-spacing:.14em;font-size:clamp(22px,5vw,34px);margin:0 0 8px}p{color:#aaa2b8;margin:0 0 18px}
canvas{display:block;width:100%;max-height:72vh;object-fit:contain;background:#090812;border:1px solid #58317e;border-radius:18px}
nav{display:flex;gap:10px;flex-wrap:wrap;margin-top:14px}button{border:0;border-radius:12px;padding:12px 18px;background:#922bff;color:white;font-weight:700}
button.secondary{background:#282037}small{display:block;color:#aaa2b8;margin-top:12px}
</style></head><body><main><h1>NUMERIC ART</h1><p>$styleName — animated portrait generated from your photo.</p>
<canvas id="art" width="720" height="900"></canvas>
<nav><button id="play">Replay animation</button><button class="secondary" id="record">Create video</button></nav>
<small id="status">Self-contained HTML — no external libraries or server required.</small></main>
<script>
const image=new Image();image.src="data:image/jpeg;base64,$imageData";
const canvas=document.getElementById('art'),ctx=canvas.getContext('2d',{alpha:false});
let pixels,started=0,raf=0;
const digits=$glyphsJson,styleKey='$styleKey',styleRgb=[$red,$green,$blue];
function prepare(){const w=canvas.width,h=canvas.height;const off=document.createElement('canvas');off.width=w;off.height=h;const c=off.getContext('2d');c.fillStyle='#090812';c.fillRect(0,0,w,h);const scale=Math.min(w/image.width,h/image.height);const dw=image.width*scale,dh=image.height*scale;c.drawImage(image,(w-dw)/2,(h-dh)/2,dw,dh);pixels=c.getImageData(0,0,w,h).data;play();}
function frame(t){const progress=Math.min(1,(t-started)/4200);ctx.fillStyle='#090812';ctx.fillRect(0,0,canvas.width,canvas.height);
const cell=8,cols=Math.ceil(canvas.width/cell),rows=Math.ceil(canvas.height/cell);
ctx.textAlign='center';ctx.textBaseline='middle';ctx.font='bold 8px monospace';
for(let y=0;y<rows;y++){for(let x=0;x<cols;x++){const px=Math.min(canvas.width-1,x*cell),py=Math.min(canvas.height-1,y*cell),i=(py*canvas.width+px)*4;
const lum=(pixels[i]*.2126+pixels[i+1]*.7152+pixels[i+2]*.0722)/255;
if(lum<.035)continue;
const reveal=Math.max(0,Math.min(1,(progress*1.7-(x/cols*.35+y/rows*.65))/.6));
if(reveal<=0)continue;
const value=Math.floor(lum*9),glow=Math.round(110+lum*145);
ctx.fillStyle='rgba('+styleRgb[0]+','+styleRgb[1]+','+styleRgb[2]+','+reveal+')';
ctx.shadowColor='rgba('+styleRgb.join(',')+','+(reveal*.65)+')';ctx.shadowBlur=['NEON_GLOW','NEON_LOVE','LOVE_GLOW'].includes(styleKey)?8:2;
ctx.fillText(digits[Math.min(digits.length-1,Math.floor(lum*(digits.length-1)))],x*cell+cell/2,y*cell+cell/2);
}}ctx.shadowBlur=0;
const count=styleKey==='MATRIX_RAIN'||styleKey==='ROSE_RAIN'?70:36;
for(let i=0;i<count;i++){const phase=(progress*(.55+(i%5)*.13)+i*.173)%1;const x=(i*83+progress*(canvas.width*.48))%canvas.width;const y=(i*127+canvas.height-phase*(canvas.height+90))%canvas.height;
ctx.fillStyle='rgba('+styleRgb.join(',')+',.78)';ctx.font='15px monospace';
if(styleKey==='GLITCH_EFFECT'&&i%3===0){ctx.fillRect(0,y,canvas.width,2);}
else if(styleKey==='PARTICLE_FLOW'){ctx.beginPath();ctx.arc(x,y,2,0,Math.PI*2);ctx.fill();}
else{ctx.fillText(digits[i%digits.length],x,y);}
}
if(progress<1)raf=requestAnimationFrame(frame);}
function play(){cancelAnimationFrame(raf);started=performance.now();raf=requestAnimationFrame(frame);}
image.onload=prepare;
document.getElementById('play').onclick=play;
document.getElementById('record').onclick=async()=>{if(!canvas.captureStream||!window.MediaRecorder){document.getElementById('status').textContent='Video recording is not supported in this browser. Try a recent Chrome or Edge.';return;}
play();const stream=canvas.captureStream(30);const mime=['video/webm;codecs=vp9','video/webm','video/mp4'].find(type=>MediaRecorder.isTypeSupported(type));if(!mime){stream.getTracks().forEach(track=>track.stop());document.getElementById('status').textContent='This browser cannot encode a downloadable video.';return;}const chunks=[];let recorder;
try{recorder=new MediaRecorder(stream,{mimeType:mime});}catch(e){stream.getTracks().forEach(track=>track.stop());document.getElementById('status').textContent='This browser cannot record the animation.';return;}
recorder.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)};recorder.onstop=()=>{const blob=new Blob(chunks,{type:recorder.mimeType});const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download='numeric-art-animation.'+(recorder.mimeType.includes('mp4')?'mp4':'webm');a.click();setTimeout(()=>URL.revokeObjectURL(url),30000);stream.getTracks().forEach(track=>track.stop());document.getElementById('status').textContent='Video saved. Browser output: '+recorder.mimeType;};
document.getElementById('status').textContent='Recording animation…';recorder.start();setTimeout(()=>{if(recorder.state==='recording')recorder.stop();},4500);};
</script></body></html>
        """.trimIndent()
    }
}

object WebsiteCodeExporter {
    fun save(context: Context, html: String): String {
        val name = "numeric_art_website_${System.currentTimeMillis()}.html"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/html")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NUMERIC ART")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create the HTML file in Downloads.")
            try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(html) }
                    ?: error("Could not open the HTML file.")
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }.also {
                    context.contentResolver.update(uri, it, null, null)
                }
            } catch (error: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw error
            }
            return "Website saved to Downloads/NUMERIC ART/$name"
        }
        val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NUMERIC ART")
        if (!directory.exists() && !directory.mkdirs()) error("Could not create the app Downloads folder.")
        val file = File(directory, name)
        FileOutputStream(file).bufferedWriter(Charsets.UTF_8).use { it.write(html) }
        return "Website saved in app Downloads/NUMERIC ART/$name"
    }
}
