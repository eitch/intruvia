// SPDX-License-Identifier: AGPL-3.0-only
export default class ErrorDialog {
    constructor(parent) {
        this.dialog = document.createElement('dialog');
        this.dialog.className = 'error-dialog';
        this.dialog.setAttribute('role', 'alertdialog');
        this.dialog.setAttribute('aria-modal', 'true');
        this.dialog.setAttribute('aria-labelledby', 'intruvia-error-title');
        this.dialog.setAttribute('aria-describedby', 'intruvia-error-message');
        const heading = document.createElement('p');
        heading.className = 'eyebrow';
        heading.textContent = 'ACTION REQUIRED';
        this.title = document.createElement('h2');
        this.title.id = 'intruvia-error-title';
        this.message = document.createElement('p');
        this.message.id = 'intruvia-error-message';
        this.message.className = 'error-dialog-message';
        const actions = document.createElement('div');
        actions.className = 'dialog-actions';
        this.closeButton = document.createElement('button');
        this.closeButton.type = 'button';
        this.closeButton.className = 'button-primary';
        this.closeButton.textContent = 'Close';
        actions.append(this.closeButton);
        this.dialog.append(heading, this.title, this.message, actions);
        parent.append(this.dialog);
        this.queue = [];
        this.current = null;
        this.restoreTarget = null;
        this.destroyed = false;
        this.closeButton.addEventListener('click', () => this.dialog.close());
        this.dialog.addEventListener('close', () => this.closed());
    }

    show(message, title = 'Request could not be completed') {
        if (this.destroyed) return;
        const entry = {title: String(title), message: String(message)};
        if (!entry.message.trim() || this.contains(entry)) return;
        if (this.current) {
            this.queue.push(entry);
            return;
        }
        this.restoreTarget = document.activeElement;
        this.present(entry);
    }

    contains(entry) {
        return this.current?.title === entry.title && this.current?.message === entry.message ||
            this.queue.some((queued) => queued.title === entry.title && queued.message === entry.message);
    }

    present(entry) {
        this.current = entry;
        this.title.textContent = entry.title;
        this.message.textContent = entry.message;
        this.dialog.showModal();
        this.closeButton.focus();
    }

    closed() {
        if (this.destroyed) return;
        const next = this.queue.shift();
        if (next) {
            this.present(next);
            return;
        }
        this.current = null;
        const target = this.restoreTarget;
        this.restoreTarget = null;
        if (target?.isConnected && !target.closest?.('[hidden]')) target.focus();
    }

    destroy() {
        this.destroyed = true;
        this.queue = [];
        this.restoreTarget = null;
        if (this.dialog.open) this.dialog.close();
        this.dialog.remove();
    }
}