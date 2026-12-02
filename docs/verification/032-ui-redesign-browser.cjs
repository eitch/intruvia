// SPDX-License-Identifier: AGPL-3.0-only
// Uses the existing real-service fixtures and locally installed Playwright only.
const {chromium} = require(process.env.PLAYWRIGHT_MODULE);
const {spawn} = require('node:child_process');
const path = require('node:path');
const assert = require('node:assert/strict');

const root = process.cwd();
const output = path.join(root, 'docs/verification');
const classpath = 'target/test-classes:target/classes:target/intruvia/lib/*:' + process.env.JUNIT_JAR;

async function withFixture(mainClass, pattern, visit) {
	const fixture = spawn(path.join(process.env.JAVA_HOME, 'bin/java'), ['-cp', classpath, mainClass], {
		cwd: path.join(root, 'intruvia-app'), stdio: ['pipe', 'pipe', 'pipe']
	});
	let browser;
	let fixtureErrors = '';
	fixture.stderr.on('data', (data) => { fixtureErrors += data; });
	try {
		const origin = await new Promise((resolve, reject) => {
			let text = '';
			const timeout = setTimeout(() => reject(new Error(`${mainClass} startup timed out\n${fixtureErrors}`)), 30000);
			fixture.stdout.on('data', (data) => {
				text += data;
				const match = text.match(pattern);
				if (match) { clearTimeout(timeout); resolve(match[1]); }
			});
			fixture.on('exit', (code) => {
				clearTimeout(timeout);
				reject(new Error(`${mainClass} exited: ${code}\n${fixtureErrors.slice(-8000)}`));
			});
		});
		browser = await chromium.launch({executablePath: '/usr/bin/chromium', headless: true, args: ['--no-sandbox']});
		await visit(browser, origin);
	} finally {
		await browser?.close();
		fixture.stdin.end();
		await new Promise((resolve) => {
			const timeout = setTimeout(() => { fixture.kill('SIGTERM'); resolve(); }, 15000);
			fixture.on('exit', () => { clearTimeout(timeout); resolve(); });
		});
	}
}

(async () => {
	const screenshots = [];
	const errors = [];
	await withFixture('li.intruvia.app.ViewerBrowserFixture', /BROWSER_FIXTURE=(http:\/\/127\.0\.0\.1:\d+)/,
		async (browser, origin) => {
			const page = await browser.newPage({viewport: {width: 1440, height: 1000}});
			page.on('pageerror', (error) => errors.push(error.message));
			await page.goto(origin);
			await page.locator('#login:not([hidden])').waitFor();
			await page.screenshot({path: path.join(output, '032-login.png')});
			screenshots.push('032-login.png');
			await page.locator('#login [name=username]').fill('viewer');
			await page.locator('#login [name=password]').fill('viewer-test-password');
			await page.getByRole('button', {name: 'Sign in', exact: true}).click();
			await page.getByText('Live · Showing recent events.', {exact: true}).waitFor();
			await page.waitForFunction(() => document.querySelectorAll('#events > li').length === 1000);
			assert.deepEqual(await page.locator('#stat-events, #stat-mapped, #stat-ips, #stat-servers').allTextContents(),
				['1,000', '167', '1', '1']);
			await page.screenshot({path: path.join(output, '032-viewer.png')});
			screenshots.push('032-viewer.png');
			await page.setViewportSize({width: 390, height: 844});
			assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
			assert.equal(await page.locator('.workspace').evaluate((element) =>
				getComputedStyle(element).gridTemplateColumns.trim().split(/\s+/).length), 1);
			assert.equal(await page.locator('.stats-grid').evaluate((element) =>
				getComputedStyle(element).gridTemplateColumns.trim().split(/\s+/).length), 2);
		});
	await withFixture('li.intruvia.app.AdminBrowserFixture', /ADMIN_BROWSER_FIXTURE=(http:\/\/127\.0\.0\.1:\d+)/,
		async (browser, origin) => {
			const page = await browser.newPage({viewport: {width: 1440, height: 1000}});
			page.on('pageerror', (error) => errors.push(error.message));
			await page.goto(origin);
			await page.locator('#login:not([hidden])').waitFor();
			await page.locator('#login [name=username]').fill('admin');
			await page.locator('#login [name=password]').fill('admin-test-password');
			await page.getByRole('button', {name: 'Sign in', exact: true}).click();
			await page.locator('#manage:not([hidden])').waitFor();
			await page.getByRole('button', {name: 'Manage access', exact: true}).click();
			await page.locator('#admin:not([hidden])').waitFor();
			await page.getByText('Changes take effect immediately. Ingestion tokens are shown only when created.',
				{exact: true}).waitFor();
			assert.equal(await page.locator('#users-panel #admin-users').count(), 1);
			assert.equal(await page.locator('#machines-panel #admin-machines').count(), 1);
			await page.screenshot({path: path.join(output, '032-admin.png')});
			screenshots.push('032-admin.png');
			await page.setViewportSize({width: 390, height: 844});
			assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
		});
	assert.deepEqual(errors, []);
	console.log(JSON.stringify({result: 'PASS', browser: 'Chromium', screenshots,
		checks: ['login, populated viewer, and access administration rendered', 'rolling snapshot metrics match fixture',
			'mobile viewer uses a single workspace column and two-column metrics',
			'user/machine details selector hooks remain intact', 'no browser JavaScript errors']}, null, 2));
})().catch((error) => { console.error(error); process.exitCode = 1; });