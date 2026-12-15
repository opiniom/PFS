param([ValidateSet('qwen3:14b','qwen3:8b')][string]$Model='qwen3:14b')
$ErrorActionPreference='Stop'
$api='http://127.0.0.1:11434/api'
if($Model -notin (Invoke-RestMethod "$api/tags").models.name){throw 'Model not installed'}
if(!('PfsCpuSample' -as [type])){
    Add-Type @"
using System;
using System.Runtime.InteropServices;
public class PfsCpuSample {
    [DllImport("kernel32.dll")] static extern bool GetSystemTimes(out long idle, out long kernel, out long user);
    public static long[] Read() {
        long i,k,u;
        if (!GetSystemTimes(out i,out k,out u)) return null;
        return new long[]{i,k+u};
    }
}
"@
}
$body=@{
    model=$Model;stream=$false;think=$false
    options=@{num_ctx=4096;num_predict=180;temperature=0.3;seed=42}
    messages=@(
        @{role='system';content='한국어 소비 코치입니다. 새 계산이나 추측 없이 제공된 가상 집계만 해석하고, 다정한 잔소리와 실천할 행동을 세 문장 이내로 제안하세요.'}
        @{role='user';content='월 지출 32만원, 예산 30만원, 잔여 예산 -2만원, 외식 18만원.'}
    )
}|ConvertTo-Json -Depth 5
foreach($run in 1,2){
    $before=[PfsCpuSample]::Read()
    $r=Invoke-RestMethod "$api/chat" -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 180
    $after=[PfsCpuSample]::Read()
    $loaded=(Invoke-RestMethod "$api/ps").models | Where-Object name -eq $Model
    if(!$loaded -or !$r.done -or $r.message.content -notmatch '[가-힣]'){throw 'Korean generation failed'}
    [pscustomobject]@{
        Model=$Model;Run=$run;Seconds=[math]::Round($r.total_duration/1e9,2)
        LoadSeconds=[math]::Round($r.load_duration/1e9,2)
        Tokens=$r.eval_count;TokensPerSecond=[math]::Round($r.eval_count*1e9/$r.eval_duration,2)
        SystemCpuPercent=if($before -and $after -and $after[1] -gt $before[1]){[math]::Round(100*(1-($after[0]-$before[0])/($after[1]-$before[1])),1)}
        ModelRamGiB=[math]::Round(($loaded.size-$loaded.size_vram)/1GB,2)
        ModelVramGiB=[math]::Round($loaded.size_vram/1GB,2)
        Finish=$r.done_reason;Text=$r.message.content
    }
}
