// SPDX-License-Identifier: AGPL-3.0-only
// Uses the existing real-service fixtures and locally installed Playwright only.
const {chromium} = require(process.env.PLAYWRIGHT_MODULE);
const {spawn} = require('node:child_process');
const path = require('node:path');
const assert = require('node:assert/strict');

const root = process.cwd();
const output = process.env.INTRUVIA_BROWSER_OUTPUT_DIR || path.join(root, 'docs/verification');
const classpath = 'target/test-classes:target/classes:target/intruvia/lib/*:' + process.env.JUNIT_JAR;

async function withFixture(mainClass, pattern, visit) {
    const fixture = spawn(path.join(process.env.JAVA_HOME, 'bin/java'), ['-cp', classpath, mainClass], {
        cwd: path.join(root, 'intruvia-app'), stdio: ['pipe', 'pipe', 'pipe']
    });
    let browser;
    let fixtureErrors = '';
    fixture.stderr.on('data', (data) => {
        fixtureErrors += data;
    });
    try {
        const origin = await new Promise((resolve, reject) => {
            let text = '';
            const timeout = setTimeout(() => reject(new Error(`${mainClass} startup timed out\n${fixtureErrors}`)), 30000);
            fixture.stdout.on('data', (data) => {
                text += data;
                const match = text.match(pattern);
                if (match) {
                    clearTimeout(timeout);
                    resolve(match[1]);
                }
            });
            fixture.on('exit', (code) => {
                clearTimeout(timeout);
                reject(new Error(`${mainClass} exited: ${code}\n${fixtureErrors.slice(-8000)}`));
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
    const screenshots = [];
    const errors = [];
    await withFixture('li.intruvia.app.ViewerBrowserFixture', /BROWSER_FIXTURE=(http:\/\/127\.0\.0\.1:\d+)/,
        async (browser, origin) => {
            const page = await browser.newPage({viewport: {width: 1440, height: 1000}});
            page.on('pageerror', (error) => errors.push(error.message));
            await page.goto(origin);
            await page.locator('#login:not([hidden])').waitFor();
            await page.screenshot({path: path.join(output, 'login.png')});
            screenshots.push('login.png');
            await page.locator('#login [name=username]').fill('viewer');
            await page.locator('#login [name=password]').fill('viewer-test-password');
            await page.getByRole('button', {name: 'Sign in', exact: true}).click();
            await page.getByText('Live · Showing recent events.', {exact: true}).waitFor();
            await page.waitForFunction(() => document.querySelectorAll('#events > li').length === 1000);
            assert.deepEqual(await page.locator('#stat-events, #stat-mapped, #stat-ips, #stat-servers').allTextContents(),
                ['1,000', '167', '1', '1']);
            assert.equal(await page.locator('#nav-map').isVisible(), true);
            assert.equal(await page.locator('#nav-dashboard').isVisible(), true);
            await page.locator('#account-trigger').click();
            assert.equal(await page.locator('#logout').isVisible(), true);
            assert.equal(await page.locator('#manage').isVisible(), false);
            await page.locator('#status').click();
            assert.equal(await page.locator('#account-actions').getAttribute('open'), null);
            await page.locator('#account-trigger').click();
            await page.keyboard.press('Escape');
            assert.equal(await page.locator('#account-actions').getAttribute('open'), null);
            assert.equal(await page.evaluate(() => document.activeElement?.id), 'account-trigger');
            await page.screenshot({path: path.join(output, 'viewer.png')});
            screenshots.push('viewer.png');
            await page.setViewportSize({width: 320, height: 780});
            await page.locator('#username').evaluate((element) => {
                element.textContent = 'viewer-'.repeat(24);
            });
            const mobileLayout = await page.evaluate(() => ({
                viewportWidth: innerWidth,
                documentWidth: document.documentElement.scrollWidth,
                header: (() => {
                    const header = document.querySelector('.site-header');
                    const bounds = header.getBoundingClientRect();
                    return {
                        left: bounds.left, right: bounds.right, width: bounds.width,
                        scrollWidth: header.scrollWidth, clientWidth: header.clientWidth,
                        controls: [...header.querySelectorAll('.account-menu, #primary-nav, #account-actions, #account-trigger')].map((element) => {
                            const controlBounds = element.getBoundingClientRect();
                            return {
                                id: element.id,
                                className: typeof element.className === 'string' ? element.className : '',
                                left: controlBounds.left,
                                right: controlBounds.right,
                                width: controlBounds.width
                            };
                        })
                    };
                })(),
                overflowingElements: [...document.querySelectorAll('body *')].map((element) => {
                    const bounds = element.getBoundingClientRect();
                    return {
                        id: element.id, className: element.className, left: bounds.left, right: bounds.right,
                        width: bounds.width, scrollWidth: element.scrollWidth, clientWidth: element.clientWidth
                    };
                }).filter((element) => element.right > innerWidth || element.left < 0).slice(-12)
            }));
            assert.ok(mobileLayout.header.left >= 0 && mobileLayout.header.right <= mobileLayout.viewportWidth
                && mobileLayout.header.scrollWidth <= mobileLayout.header.clientWidth, JSON.stringify(mobileLayout));
            await page.locator('#account-trigger').click();
            const accountDropdown = await page.locator('#account-dropdown').boundingBox();
            assert.ok(accountDropdown);
            assert.ok(accountDropdown.x >= 0 && accountDropdown.x + accountDropdown.width <= 320);
            await page.locator('#nav-dashboard').click();
            assert.equal(await page.locator('#account-actions').getAttribute('open'), null);
            await page.locator('#nav-map').click();
            await page.locator('#nav-map[aria-current="page"]').waitFor();
            assert.equal(await page.locator('.workspace').evaluate((element) =>
                getComputedStyle(element).gridTemplateColumns.trim().split(/\s+/).length), 1);
            assert.equal(await page.locator('#viewer .stats-grid').evaluate((element) =>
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
            await page.locator('#account-trigger').click();
            await page.locator('#manage:not([hidden])').waitFor();
            await page.getByRole('button', {name: 'Administration', exact: true}).click();
            await page.locator('#admin:not([hidden])').waitFor();
            assert.equal(await page.locator('#account-actions').getAttribute('data-page'), 'admin');
            assert.equal(await page.locator('#manage').getAttribute('aria-current'), 'page');
            await page.getByText('Changes take effect immediately. Ingestion tokens are shown only when created.',
                {exact: true}).waitFor();
            assert.equal(await page.locator('#users-panel #admin-users').count(), 1);
            assert.equal(await page.locator('#machines-panel #admin-machines').count(), 1);
            await page.screenshot({path: path.join(output, 'admin.png')});
            screenshots.push('admin.png');
            await page.setViewportSize({width: 390, height: 844});
            assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
        });
    assert.deepEqual(errors, []);
    console.log(JSON.stringify({
        result: 'PASS', browser: 'Chromium', screenshots,
        checks: ['login, populated viewer, and access administration rendered', 'account menu authorization, outside dismissal, Escape focus restoration, navigation dismissal, and active administration state',
            'long usernames and account dropdown fit a 320px viewport', 'rolling snapshot metrics match fixture',
            'mobile viewer uses a single workspace column and two-column metrics',
            'user/machine details selector hooks remain intact', 'no browser JavaScript errors']
    }, null, 2));
})().catch((error) => {
    console.error(error);
    process.exitCode = 1;
});