"""Pack the anonymous clips into a self-contained listening sheet."""
from pathlib import Path
import subprocess, base64, json, sys

folder=Path(sys.argv[1])
key=json.loads((folder/'key.json').read_text())
groups=[
('Коридор','Где рассказчик делает паузу? Разборчиво ли «едва слышный свист»?'),
('Вопрос','На какое слово падает акцент — «слышишь» или «моря»?'),
('Тихие согласные','Слышны ли «лист», «шорох», «ключ»? Есть ли свист в паузах?'),
('Диалог','Различаются ли «стои́т ли у двери» и «сто́ит ли открывать»?'),
('Один голос, две версии','Меняется ли подача на стыке после «за стеной»? Если не слышите разницы, так и отметьте.'),
('Мельница','Два фрагмента чтения подряд. Как звучит переход «мельницы» → «и вернуться»?')]
page=['''<!doctype html><html lang="ru"><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Nocturne • Сравнение голосов</title>
<style>
body{max-width:680px;margin:auto;padding:18px;background:#101920;color:#f2f5ee;font:17px/1.5 system-ui}
h1,h2{font:normal 2em Georgia;color:#ffda9e;margin-bottom:.3em}h2{font-size:1.6em}
section{border-top:1px solid #395058;margin:2em 0}p{color:#c1d6df}
article{background:#192a34;border-radius:16px;margin:10px 0;padding:14px}
b{color:#ffda9e}audio{width:100%;margin:.6em 0}select,input{font:inherit;background:#101920;color:white;border:1px solid #48616c;padding:6px;border-radius:8px;max-width:90%}input{width:94%;margin-top:10px}summary{cursor:pointer;color:#ffda9e}li{overflow-wrap:anywhere}
</style>
<main><h1>Как звучит рассказчик?</h1><p>Сравните варианты внутри каждой группы при одной громкости. Оцените естественность от 1 до 5. Ответы видны только здесь и исчезнут при закрытии страницы. Ничего не отправляется.</p>''']
for i,(title,hint) in enumerate(groups,1):
    page.append(f'<section><h2>{i} · {title}</h2><p>{hint}</p>')
    for label in key:
        if int(label[:2])!=i:continue
        data=subprocess.check_output(['ffmpeg','-v','error','-i',str(folder/(label+'.flac')),
             '-ar','22050','-b:a','64k','-f','mp3','-'])
        encoded=base64.b64encode(data).decode()
        page.append(f'''<article><b>Вариант {label}</b>
<audio preload="none" controls src="data:audio/mpeg;base64,{encoded}"></audio>
<label>Естественность <select><option>—</option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></label>
<input aria-label="Заметка {label}" placeholder="Что слышно в этом варианте?"></article>''')
    page.append('</section>')
page.append('<details><summary>Раскрыть варианты после сравнения</summary><ul>')
for label,(file,gain) in key.items():
    source='Piper · Денис' if file.startswith('piper') else 'Qwen3-TTS · Ryan'
    if file.startswith('stock-ab-'):
        _,_,slot,n,stage=file[:-4].split('-')
        source='Silero · '+('Евгений' if slot=='16' else 'Айдар')
        source+={'base':'','colour':' + OpenVoice','restored':' + OpenVoice и обработка согласных'}[stage]
        if n in ('2','3'):source+=' · акцент на «'+('слышишь' if n=='2' else 'моря')+'»'
    if label.startswith('05'):source='Silero + OpenVoice · '+('исходная версия' if file.startswith('control/') else 'с изменением контура')
    if label.startswith('06'):source='Айдар · два вызова Speech.render без дополнительной паузы'
    page.append(f'<li>{label} — {source}</li>')
page.append('</ul></details><p>Для проверки тонких различий используйте FLAC. На странице встроены копии MP3.</p></main></html>')
(folder.parent/'listen.html').write_text('\n'.join(page))
