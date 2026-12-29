$paths = @(
 "Honda/2005/Accord%20DX%2C%20Standard/Repair%20and%20Diagnosis/Quick%20Lookups/DTC%20Index%20%28Except%20Hybrid%20%26%20V6%29/",
 "Honda/2005/Accord%20DX%2C%20Standard/Repair%20and%20Diagnosis/Engine%20Mechanical/Cooling%20Fan/Fan%20Controls%20%28Except%20Hybrid%20%26%20V6%29/",
 "Honda/2005/Accord%20DX%2C%20Standard/Repair%20and%20Diagnosis/Engine%20Mechanical/Cooling%20Fan/",
 "Honda/2005/Accord%20DX%2C%20Standard/Repair%20and%20Diagnosis/Quick%20Lookups/Fluids/Engine%20Oil/",
 "Honda/2005/Accord%20DX%2C%20Standard/Repair%20and%20Diagnosis/Engine%20Mechanical/Engine%20Oil/"
)
foreach ($p in $paths) {
  $u = "https://lemon.cjdesign.page/$p"
  $code = curl.exe -s -o "$env:TEMP\scan.html" -w "%{http_code}" $u
  if ($code -ne "200") { Write-Output "$code $p"; continue }
  $c = Get-Content "$env:TEMP\scan.html" -Raw
  $hrefs = [regex]::Matches($c, '<a\s[^>]*?href=["'']([^"'']+)["'']')
  $real = $hrefs | Where-Object { $_.Groups[1].Value -notmatch '^(/|#|http)' -and $_.Groups[1].Value -notmatch 'about\.html' }
  $names = [regex]::Matches($c, '<a\s[^>]*?name=["'']([^"'']+)["'']')
  Write-Output ("$code " + $p.Split('/')[-1] + " hrefs=" + $real.Count + " names=" + $names.Count + " len=" + $c.Length)
}