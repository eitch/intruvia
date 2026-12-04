// SPDX-License-Identifier: AGPL-3.0-only
// Uses the existing real-service fixture and locally installed Playwright only.
const {chromium} = require(process.env.PLAYWRIGHT_MODULE);
const {spawn} = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');

const root = process.cwd();
const output = process.env.INTRUVIA_BROWSER_OUTPUT_DIR || path.join(root, 'docs/verification');
const classpath = 'target/test-classes:target/classes:target/intruvia/lib/*:' + process.env.JUNIT_JAR;

async function withFixture(visit) {
    const fixture = spawn(path.join(process.env.JAVA_HOME, 'bin/java'), ['-cp', classpath,
        'li.intruvia.app.AdminBrowserFixture'], {
        cwd: path.join(root, 'intruvia-app'),
        stdio: ['pipe', 'pipe', 'pipe']
    });
    let browser;
    let fixtureErrors = '';
    fixture.stderr.on('data', (data) => {
        fixtureErrors += data;
    });
    try {
        const origin = await new Promise((resolve, reject) => {
            let text = '';
            const timeout = setTimeout(() => reject(new Error(`Admin browser fixture startup timed out\n${fixtureErrors}`)), 30000);
            fixture.stdout.on('data', (data) => {
                text += data;
                const match = text.match(/ADMIN_BROWSER_FIXTURE=(http:\/\/127\.0\.0\.1:\d+)/);
                if (match) {
                    clearTimeout(timeout);
                    resolve(match[1]);
                }
            });
            fixture.on('exit', (code) => {
                clearTimeout(timeout);
                reject(new Error(`Admin browser fixture exited: ${code}\n${fixtureErrors.slice(-8000)}`));
            });
        });
        const launchOptions = {headless: true, args: ['--no-sandbox']};
        if (process.env.CHROMIUM_EXECUTABLE_PATH) launchOptions.executablePath = process.env.CHROMIUM_EXECUTABLE_PATH;
        browser = await chromium.launch(launchOptions);
        await visit(browser, origin);
    } finally {
        await browser?.close();
        fixture.stdin.end();
        await new Promise((resolve) => {
            const timeout = setTimeout(() => {
                fixture.kill('SIGTERM');
                resolve();
            }, 15000);
            fixture.on('exit', () => {
                clearTimeout(timeout);
                resolve();
            });
        });
    }
}

(async () => {
    fs.mkdirSync(output, {recursive: true});
    const errors = [];
    const deletions = [];
    const screenshots = [];
    await withFixture(async (browser, origin) => {
        const page = await browser.newPage({viewport: {width: 1440, height: 1000}});
        page.setDefaultTimeout(15000);
        page.on('pageerror', (error) => errors.push(error.message));
        page.on('request', (request) => {
            if (request.method() === 'DELETE') deletions.push(request.url());
            if (!request.url().startsWith(origin)) errors.push(`Unexpected external request: ${request.url()}`);
        });
        await page.goto(origin);
        await page.locator('#login:not([hidden])').waitFor();
        await page.locator('#login [name=username]').fill('admin');
        await page.locator('#login [name=password]').fill('admin-test-password');
        await page.getByRole('button', {name: 'Sign in', exact: true}).click();
        await page.locator('#manage:not([hidden])').waitFor();
        await page.getByRole('button', {name: 'Administration', exact: true}).click();
        await page.locator('#admin:not([hidden])').waitFor();
        assert.equal(await page.locator('#admin-title').innerText(), 'Users & machines');
        assert.ok(await page.getByText('Manage who can view security activity and which servers can report it.').isVisible());
        assert.deepEqual(await page.locator('#users-panel thead th').allTextContents(),
            ['Name', 'Username', 'Account type', 'Status', 'Actions']);
        assert.deepEqual(await page.locator('#machines-panel thead th').allTextContents(),
            ['Machine', 'Instance ID', 'Status', 'Tokens', 'Actions']);
        assert.equal(await page.locator('#users-count').innerText(), String(await page.locator('#admin-users > tr').count()));
        const machines = page.locator('#admin-machines > tr').filter({has: page.locator('td:not(.table-empty)')});
        assert.equal(await page.locator('#machines-count').innerText(), String(await machines.count()));
        assert.ok(await page.locator('#admin-users > tr').first().getByRole('button', {name: /^Manage user /}).isVisible());
        await page.screenshot({path: path.join(output, 'admin-tables-desktop.png')});
        screenshots.push('admin-tables-desktop.png');

        const createUserButton = page.getByRole('button', {name: 'Create user', exact: true});
        await createUserButton.click();
        assert.ok(await page.locator('#create-user-dialog').evaluate((dialog) => dialog.open));
        await page.keyboard.press('Escape');
        await page.locator('#create-user-dialog:not([open])').waitFor({state: 'hidden'});
        assert.ok(await createUserButton.evaluate((button) => document.activeElement === button));

        const adminRow = page.locator('#admin-users > tr').filter({hasText: 'admin'});
        const manageAdmin = adminRow.getByRole('button', {name: 'Manage user admin'});
        await manageAdmin.click();
        assert.ok(await page.locator('#admin-detail-dialog').evaluate((dialog) => dialog.open));
        assert.ok(await page.locator('#admin-detail-dialog').getByRole('heading', {name: /Manage/}).isVisible());
        await page.keyboard.press('Escape');
        await page.locator('#admin-detail-dialog:not([open])').waitFor({state: 'hidden'});
        assert.ok(await manageAdmin.evaluate((button) => document.activeElement === button));

        await createUserButton.click();
        await page.locator('#create-user-form [name=username]').fill('dialog-cancel-user');
        await page.locator('#create-user-form [name=firstName]').fill('Dialog');
        await page.locator('#create-user-form [name=lastName]').fill('Cancel');
        await page.locator('#create-user-form [name=password]').fill('dialog-cancel-password');
        await page.getByRole('button', {name: 'Create account', exact: true}).click();
        const createdUser = page.locator('#admin-users > tr').filter({hasText: 'dialog-cancel-user'});
        await createdUser.waitFor();
        await createdUser.getByRole('button', {name: 'Manage user dialog-cancel-user'}).click();
        const detail = page.locator('#admin-detail-dialog');
        await detail.getByRole('button', {name: 'Delete account', exact: true}).click();
        const confirm = page.locator('.confirm-dialog');
        await confirm.waitFor({state: 'visible'});
        assert.ok(await confirm.evaluate((dialog) => dialog.open));
        assert.equal(await confirm.evaluate((dialog) => document.activeElement.textContent), 'Cancel');
        const bounds = await confirm.boundingBox();
        await page.mouse.click(Math.max(1, bounds.x - 12), Math.max(1, bounds.y - 12));
        assert.ok(await confirm.evaluate((dialog) => dialog.open), 'A backdrop click must not dismiss confirmation');
        await confirm.getByRole('button', {name: 'Cancel', exact: true}).click();
        await page.waitForFunction(() => document.querySelector('#admin-detail-dialog').open);
        assert.ok(await detail.evaluate((dialog) => dialog.open), 'The detail dialog should reopen after cancellation');
        assert.equal(await createdUser.count(), 1, 'Cancel must leave the account intact');
        assert.deepEqual(deletions, [], 'Cancel must not issue a delete request');
        await detail.getByRole('button', {name: 'Close user details'}).click();

        await page.setViewportSize({width: 390, height: 844});
        assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), 'User table must not overflow on mobile');
        assert.equal(await page.locator('#admin-users > tr').first().evaluate((row) => getComputedStyle(row).display), 'block');
        await page.screenshot({path: path.join(output, 'admin-tables-mobile.png')});
        screenshots.push('admin-tables-mobile.png');
        await page.locator('#machines-tab').click();
        assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), 'Machine table must not overflow on mobile');
        assert.equal(await page.locator('#admin-machines > tr').first().evaluate((row) => getComputedStyle(row).display), 'block');
        assert.deepEqual(errors, []);
        console.log(JSON.stringify({
            result: 'PASS', browser: browser.version(), screenshots, checks: [
                'user and machine table headers, counts, and row actions',
                'create/detail dialogs open, Escape closes, and focus returns to the opener',
                'destructive confirmation focuses Cancel, ignores backdrop clicks, and cancellation leaves data untouched',
                'user and machine tables collapse into cards without mobile horizontal overflow',
                'no browser errors or external requests'
            ]
        }, null, 2));
    });
})().catch((error) => {
    console.error(error);
    process.exitCode = 1;
});
