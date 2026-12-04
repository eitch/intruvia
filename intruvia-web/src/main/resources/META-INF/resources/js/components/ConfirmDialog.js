// SPDX-License-Identifier: AGPL-3.0-only
export default class ConfirmDialog {
    constructor(parent) {
        this.dialog = document.createElement('dialog');
        this.dialog.className = 'confirm-dialog';
        this.dialog.setAttribute('aria-labelledby', 'confirm-dialog-title');
        const heading = document.createElement('p');
        heading.className = 'eyebrow';
        heading.textContent = 'CONFIRM ACTION';
        this.title = document.createElement('h2');
        this.title.id = 'confirm-dialog-title';
        this.message = document.createElement('p');
        this.details = document.createElement('p');
        this.details.className = 'caption';
        const actions = document.createElement('div');
        actions.className = 'dialog-actions';
        this.cancelButton = document.createElement('button');
        this.cancelButton.type = 'button';
        this.cancelButton.className = 'button-ghost';
        this.cancelButton.textContent = 'Cancel';
        this.confirmButton = document.createElement('button');
        this.confirmButton.type = 'button';
        this.confirmButton.textContent = 'Confirm';
        actions.append(this.cancelButton, this.confirmButton);
        this.dialog.append(heading, this.title, this.message, this.details, actions);
        parent.append(this.dialog);
        this.cancelButton.addEventListener('click', () => this.dialog.close('cancel'));
        this.confirmButton.addEventListener('click', () => this.dialog.close('confirm'));
        this.dialog.addEventListener('cancel', (event) => {
            event.preventDefault();
            this.dialog.close('cancel');
        });
        this.dialog.addEventListener('close', () => {
            const restore = this.restoreTarget;
            this.restoreTarget = null;
            if (restore?.isConnected && !restore.closest('[hidden]')) restore.focus();
            const resolve = this.resolve;
            this.resolve = null;
            resolve?.(this.dialog.returnValue === 'confirm');
        });
    }

    confirm({title, message, details = '', confirmLabel = 'Confirm', danger = false}) {
        if (this.dialog.open || this.resolve) return Promise.resolve(false);
        this.restoreTarget = document.activeElement;
        this.title.textContent = title;
        this.message.textContent = message;
        this.details.textContent = details;
        this.details.hidden = !details;
        this.confirmButton.textContent = confirmLabel;
        this.confirmButton.className = danger ? 'button-danger' : 'button-primary';
        this.dialog.returnValue = '';
        const result = new Promise((resolve) => {
            this.resolve = resolve;
        });
        this.dialog.showModal();
        (danger ? this.cancelButton : this.confirmButton).focus();
        return result;
    }

    cancel() {
        if (this.dialog.open) this.dialog.close('cancel');
    }

    destroy() {
        this.cancel();
        this.dialog.remove();
    }
}
