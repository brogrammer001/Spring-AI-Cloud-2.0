$ErrorActionPreference = 'Stop'
$enc = New-Object System.Text.UTF8Encoding($false)
$src = 'src\views\index.vue'
$l = Get-Content -LiteralPath $src

$body = $l[52..137]
$body = $body | ForEach-Object { if ($_ -match '^ {10}') { $_.Substring(10) } else { $_ } }
$body = $body | ForEach-Object {
  $line = $_
  $line = $line -replace 'v-for="\(message, index\) in messages" :key="index" class="message-row"', 'class="message-row"'
  $line = $line -replace 'settingsStore\.isDark', 'isDark'
  $line = $line -replace "userStore\.nickName \|\| userStore\.name \|\| '用户'", 'userName'
  $line = $line -replace 'userStore\.avatar && userStore\.avatar\.trim\(\) \? userStore\.avatar : defAva', 'userAvatar'
  $line = $line -replace 'toggleToolDetail\(message\)', "`$emit('toggle-tool')"
  $line = $line -replace 'ensureFormData\(index\)', 'formData'
  $line = $line -replace 'isAllSelected\(index\)', 'allSelected'
  $line = $line -replace 'handleConfirmAction\(index, approved\)', "`$emit('confirm', approved)"
  $line = $line -replace 'handleFormSubmit\(index\)', "`$emit('submit')"
  $line = $line -replace 'handleFormCancel\(index\)', "`$emit('cancel')"
  $line = $line -replace 'toggleCandidate\(index, id\)', "`$emit('toggle-candidate', id)"
  $line = $line -replace 'toggleSelectAll\(index\)', "`$emit('toggle-all')"
  $line = $line -replace 'dataCurrentPage\(message\)', 'page'
  $line = $line -replace 'dataShownRange\(message\)', 'range'
  $line = $line -replace 'canPrevPage\(message\)', 'canPrev'
  $line = $line -replace 'hasMoreRows\(message\)', 'canMore'
  $line = $line -replace 'requestPrevPage\(index\)', "`$emit('pager-prev')"
  $line = $line -replace 'requestMoreRows\(index, false\)', "`$emit('pager-next')"
  $line = $line -replace 'requestMoreRows\(index, true\)', "`$emit('pager-more')"
  $line = $line -replace 'retryMessage\(index\)', "`$emit('retry')"
  $line
}

$tail = Get-Content -LiteralPath '.refactor-temp\chat-message-tail.txt'
$file = @('<template>') + @($body) + @($tail)
$compPath = (Resolve-Path -LiteralPath 'src\features\ai-chat\components\page').Path + '\ChatMessageItem.vue'
[System.IO.File]::WriteAllLines($compPath, $file, $enc)

$usage = Get-Content -LiteralPath '.refactor-temp\chat-message-usage.txt'
$out = @($l[0..51]) + @($usage) + @($l[138..($l.Count - 1)])
[System.IO.File]::WriteAllLines((Resolve-Path -LiteralPath $src).Path, $out, $enc)

"component lines=$($file.Count)  vue lines=$($out.Count)"
"root=$($body[0])"
