# Liga o Jura ao banco PostgreSQL na nuvem (Neon) ou volta para o banco local do computador.
#
# Guarda os dados como variaveis de ambiente do SEU usuario do Windows:
# a senha do banco nao fica no codigo nem vai para o GitHub.
#
# Como rodar: clique com o botao direito neste arquivo > "Executar com o PowerShell"
# Para voltar ao banco local:  powershell -ExecutionPolicy Bypass -File .\configurar-banco.ps1 -Local

param([switch]$Local)
$ErrorActionPreference = 'Stop'

function Remover-Configuracao {
    'JURA_PERFIL', 'JURA_BANCO_URL', 'JURA_BANCO_USUARIO', 'JURA_BANCO_SENHA' |
        ForEach-Object { [Environment]::SetEnvironmentVariable($_, $null, 'User') }
}

Write-Host ''
Write-Host '=== Jura · Banco de dados na nuvem (Neon) ===' -ForegroundColor Cyan
Write-Host ''

if ($Local) {
    Remover-Configuracao
    Write-Host 'Pronto: o Jura volta a usar o banco do computador (pasta data).' -ForegroundColor Green
    Write-Host 'Feche o Jura e abra de novo.'
    Write-Host ''
    Read-Host 'Tecle Enter para fechar' | Out-Null
    exit 0
}

Write-Host 'Antes de continuar:'
Write-Host '  1. Crie a conta em https://neon.tech (plano Free) com o e-mail do escritório.'
Write-Host '  2. Crie um projeto chamado "jura". Em "Region", escolha São Paulo, se aparecer.'
Write-Host '  3. No painel do projeto, clique em "Connect" e copie o "Connection string".'
Write-Host '     Ele começa com postgresql:// e já traz o usuário e a senha.'
Write-Host ''
Write-Host 'Cole o endereço abaixo (ele não aparece na tela, porque contém a senha).' -ForegroundColor Yellow
Write-Host ''

$segura = Read-Host 'Connection string do Neon' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
try {
    $texto = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr).Trim().Trim("'").Trim('"')
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
}
# Aceita tambem o comando inteiro copiado do painel (psql 'postgresql://...')
if ($texto -match "(postgres(?:ql)?://[^'`"\s]+)") { $texto = $Matches[1] }

if ($texto -notmatch '^postgres(?:ql)?://(?<usuario>[^:@/]+):(?<senha>[^@/]+)@(?<servidor>[^/:?]+)(?::(?<porta>\d+))?/(?<banco>[^?]+)') {
    Write-Host 'Não reconheci o endereço. Ele deve ser parecido com:' -ForegroundColor Red
    Write-Host '  postgresql://usuario:senha@ep-nome-123456.sa-east-1.aws.neon.tech/neondb?sslmode=require'
    Write-Host 'Nada foi alterado.'
    Read-Host 'Tecle Enter para fechar' | Out-Null
    exit 1
}
$usuario = [Uri]::UnescapeDataString($Matches.usuario)
$senha = [Uri]::UnescapeDataString($Matches.senha)
# Conexao direta (sem o "-pooler" do Neon): o controle de versao da estrutura do banco precisa dela
$servidor = $Matches.servidor -replace '-pooler(?=\.)', ''
$porta = if ($Matches.porta) { $Matches.porta } else { '5432' }
$banco = $Matches.banco
$url = "jdbc:postgresql://${servidor}:${porta}/${banco}?sslmode=require"

[Environment]::SetEnvironmentVariable('JURA_BANCO_URL', $url, 'User')
[Environment]::SetEnvironmentVariable('JURA_BANCO_USUARIO', $usuario, 'User')
[Environment]::SetEnvironmentVariable('JURA_BANCO_SENHA', $senha, 'User')
[Environment]::SetEnvironmentVariable('JURA_PERFIL', 'nuvem', 'User')
$senha = $null; $texto = $null

Write-Host ''
Write-Host "Pronto: o Jura vai usar o banco $banco em $servidor." -ForegroundColor Green
Write-Host ''
Write-Host 'Próximos passos:'
Write-Host '  - Se o Jura já tem dados no computador, eles precisam ser copiados para a nuvem uma vez'
Write-Host '    (veja "Banco de dados na nuvem" no README) antes de usar o sistema.'
Write-Host '  - Feche o Jura e abra de novo (e feche/abra o terminal, se iniciar por ele).'
Write-Host '  - Para voltar ao banco do computador, rode este arquivo com -Local.'
Write-Host ''
Read-Host 'Tecle Enter para fechar' | Out-Null
