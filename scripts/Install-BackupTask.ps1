param([ValidatePattern('^([01][0-9]|2[0-3]):[0-5][0-9]$')][string]$At='03:00')
$ErrorActionPreference='Stop'
$task='PFS-MySQL-Daily'
$script=(Resolve-Path (Join-Path $PSScriptRoot 'Backup-MySQL.ps1')).Path
$who=[Security.Principal.WindowsIdentity]::GetCurrent().Name
$principal=New-ScheduledTaskPrincipal -UserId $who -LogonType Interactive -RunLevel Limited
$trigger=New-ScheduledTaskTrigger -Daily -At ([datetime]::ParseExact($At,'HH:mm',[cultureinfo]::InvariantCulture))
$action=New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -Argument "-NoProfile -NonInteractive -ExecutionPolicy RemoteSigned -File ""$script"""
$settings=New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 1)
# Register without Force to preserve any existing task.
Register-ScheduledTask -TaskName $task -Action $action -Trigger $trigger -Principal $principal -Settings $settings | Select-Object TaskName,State
