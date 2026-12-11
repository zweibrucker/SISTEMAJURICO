# Configura o envio de e-mails do Jura (usado pelo "Esqueci minha senha").
#
# Guarda os dados como variaveis de ambiente do SEU usuario do Windows:
# a senha nao fica no codigo nem vai para o GitHub.
#
# Como rodar: clique com o botao direito neste arquivo > "Executar com o PowerShell"
# (ou, num terminal na pasta do sistema:  powershell -ExecutionPolicy Bypass -File .\configurar-email.ps1)

$ErrorActionPreference = 'Stop'

Write-Host ''
Write-Host '=== Jura · Configurar envio de e-mails (Gmail) ===' -ForegroundColor Cyan
Write-Host ''
Write-Host 'Antes de continuar, crie uma "senha de app" no Google:'
Write-Host '  1. Entre em https://myaccount.google.com/security com a conta do escritório.'
Write-Host '  2. Ative a "Verificação em duas etapas" (obrigatória para senhas de app).'
Write-Host '  3. Abra https://myaccount.google.com/apppasswords, dê o nome "Jura" e clique em Criar.'
Write-Host '  4. Copie a senha de 16 letras que aparecer (os espaços não importam).'
Write-Host ''
Write-Host 'Use a senha de app, não a senha normal do Gmail.' -ForegroundColor Yellow
Write-Host ''

$atual = [Environment]::GetEnvironmentVariable('SPRING_MAIL_USERNAME', 'User')
$pergunta = 'E-mail do Gmail que vai enviar as mensagens'
if ($atual) { $pergunta += " [Enter para manter $atual]" }
$email = (Read-Host $pergunta).Trim()
if (-not $email) { $email = $atual }
if (-not $email -or $email -notmatch '^[^@\s]+@[^@\s]+\.[^@\s]+$') {
    Write-Host 'E-mail inválido. Nada foi alterado.' -ForegroundColor Red
    exit 1
}

$segura = Read-Host 'Senha de app (16 letras; não aparece ao digitar)' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
try {
    $senha = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) -replace '\s', ''
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
}
if (-not $senha) {
    Write-Host 'Senha vazia. Nada foi alterado.' -ForegroundColor Red
    exit 1
}

[Environment]::SetEnvironmentVariable('SPRING_MAIL_HOST', 'smtp.gmail.com', 'User')
[Environment]::SetEnvironmentVariable('SPRING_MAIL_PORT', '587', 'User')
[Environment]::SetEnvironmentVariable('SPRING_MAIL_USERNAME', $email, 'User')
[Environment]::SetEnvironmentVariable('SPRING_MAIL_PASSWORD', $senha, 'User')
$senha = $null

Write-Host ''
Write-Host "Pronto: o Jura vai enviar e-mails como $email." -ForegroundColor Green
Write-Host ''
Write-Host 'Próximos passos:'
Write-Host '  1. Feche o Jura e abra de novo (e feche/abra o terminal, se iniciar por ele),'
Write-Host '     para ele ler a configuração nova.'
Write-Host '  2. Entre como gestora, vá em Colaboradores e clique em "Enviar e-mail de teste".'
Write-Host ''
Write-Host 'Para remover a configuração, rode este comando no PowerShell:'
Write-Host "  'HOST','PORT','USERNAME','PASSWORD' | % { [Environment]::SetEnvironmentVariable(""SPRING_MAIL_`$_"", `$null, 'User') }"
Write-Host ''
Read-Host 'Tecle Enter para fechar' | Out-Null
