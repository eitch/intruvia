// SPDX-License-Identifier: AGPL-3.0-only
export class ApiError extends Error {
    constructor(status, message = null) {
        super(message || (status === 401 ? 'Your session has ended. Sign in again to continue.' :
            status === 403 ? 'You do not have permission to perform this action.' :
                status === 404 ? 'The requested item was not found. Reload and try again.' :
                    status === 409 ? 'This change conflicts with the current state. Reload and try again.' :
                        status === 413 ? 'The submitted data is too large. Reduce it and try again.' :
                            status === 415 ? 'Intruvia requires UTF-8 JSON for this request.' :
                                status === 429 ? 'Too many requests were made. Wait briefly, then try again.' :
                                    status === 502 ? 'The notification destination did not respond. Check its address and TLS certificate.' :
                                        status === 503 ? 'Intruvia is temporarily unable to complete this request. Try again later.' :
                                            status >= 500 ? 'Intruvia encountered a service error. Try again later.' :
                                                status === 400 ? 'The request was not accepted. Check required fields and values.' :
                                                    'Intruvia could not complete the request. Check the service connection and try again.'));
        this.status = status;
    }
}

export async function request(path, {method = 'GET', body, signal} = {}) {
    const headers = {Accept: 'application/json'};
    if (method !== 'GET') headers['X-Intruvia-CSRF'] = '1';
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    let response;
    try {
        response = await fetch(path, {
            method, headers, signal, credentials: 'same-origin', cache: 'no-store',
            redirect: 'error', body: body === undefined ? undefined : JSON.stringify(body)
        });
    } catch (error) {
        if (error.name === 'AbortError') throw error;
        throw new ApiError(0, 'Intruvia could not be reached. Check the connection and try again.');
    }
    if (!response.ok) {
        let message = null;
        try {
            const payload = await response.clone().json();
            message = payload?.error?.message ?? null;
        } catch {
            // Use the status-specific fallback when a response has no API error payload.
        }
        throw new ApiError(response.status, message);
    }
    return response.status === 204 ? null : response.json();
}
