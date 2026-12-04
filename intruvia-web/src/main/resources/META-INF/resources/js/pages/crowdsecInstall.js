// SPDX-License-Identifier: AGPL-3.0-only

const CONFIG_PATH = '/etc/crowdsec/notifications/intruvia.yaml';

export function crowdsecSetupPython() {
    return `import getpass,json,os,sys,warnings
origin=sys.argv[1]
path=sys.argv[2]
try:
	with warnings.catch_warnings():
		warnings.simplefilter("error",getpass.GetPassWarning)
		token=getpass.getpass("Intruvia token ID:value: ")
except getpass.GetPassWarning:
	print("An interactive terminal is required to enter the token without echo.",file=sys.stderr)
	raise SystemExit(2)
token_id,separator,token_value=token.partition(":")
if not token_id or not separator or not token_value or any(ord(char)<32 for char in token):
	print("Enter the token ID:value shown by Intruvia.",file=sys.stderr)
	raise SystemExit(2)
directory=os.path.dirname(path)
os.makedirs(directory,mode=0o700,exist_ok=True)
content=("type: http\\n"
	"name: intruvia\\n"
	"log_level: info\\n"
	"format: |\\n"
	"  {{ . | toJson }}\\n"
	"url: "+origin+"/api/v1/crowdsec/events\\n"
	"method: POST\\n"
	"headers:\\n"
	"  Authorization: "+json.dumps("Bearer "+token)+"\\n"
	"  Content-Type: application/json\\n")
fd=None
created=False
try:
	fd=os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
	created=True
	with os.fdopen(fd,"w",encoding="utf-8") as target:
		fd=None
		target.write(content)
		target.flush()
		os.fsync(target.fileno())
	os.chmod(path,0o600)
except FileExistsError:
	print("Refusing to overwrite existing "+path,file=sys.stderr)
	raise SystemExit(1)
except OSError as error:
	if fd is not None:
		os.close(fd)
	if created:
		try:
			os.unlink(path)
		except OSError:
			pass
	print("Unable to create the CrowdSec plugin configuration ("+type(error).__name__+").",file=sys.stderr)
	raise SystemExit(1)
print("Created "+path+". Add intruvia to an existing profile and reload CrowdSec manually.")`;
}

function quote(value) {
    return `'${value.replaceAll("'", "'\\''")}'`;
}

export function crowdsecInstallCommand(origin) {
    let url;
    try {
        url = new URL(origin);
    } catch {
        return null;
    }
    if (url.protocol !== 'https:' || url.origin !== origin) return null;
    const script = `exec(${JSON.stringify(crowdsecSetupPython())})`;
    return `sudo python3 -c ${quote(script)} ${quote(origin)} ${quote(CONFIG_PATH)}`;
}