// SPDX-License-Identifier: AGPL-3.0-only
import {request} from './transport.js';

export const getSession = (signal) => request('/api/v1/session', {signal});
export const login = (username, password, signal) => request('/api/v1/session', {
    method: 'POST',
    body: {username, password},
    signal
});
export const logout = (signal) => request('/api/v1/session', {method: 'DELETE', signal});
export const getOidcConfig = (signal) => request('/api/v1/oidc/config', {signal});
export const beginOidcLogin = (signal) => request('/api/v1/strolch/oidc/login', {method: 'POST', signal});
export const getSnapshot = (signal) => request('/api/v1/events/snapshot?limit=1', {signal});
export const getEventPage = (after, through, since, signal) => {
    const query = new URLSearchParams({after: String(after), through: String(through), since, limit: '1000'});
    return request(`/api/v1/events?${query}`, {signal});
};
export const getMetrics = (signal) => request('/api/v1/events/metrics', {signal});
export const searchEvents = (ip, {after, through, order, cursor, limit = 100}, signal) => {
    const query = new URLSearchParams({ip, limit: String(limit)});
    if (order != null) query.set('order', order);
    if (cursor != null) query.set('cursor', cursor);
    if (after != null) query.set('after', String(after));
    if (through != null) query.set('through', String(through));
    return request(`/api/v1/events/search?${query}`, {signal});
};
export const searchMachineEvents = (machine, {after, through, order, cursor, limit = 100}, signal) => {
    const query = new URLSearchParams({machine, limit: String(limit)});
    if (order != null) query.set('order', order);
    if (cursor != null) query.set('cursor', cursor);
    if (after != null) query.set('after', String(after));
    if (through != null) query.set('through', String(through));
    return request(`/api/v1/events/search?${query}`, {signal});
};
export const getWorldBoundaries = (signal) => request('./data/world-110m.geojson', {signal});
export const getUsers = (signal) => request('/api/v1/admin/users', {signal});
export const getExternalIdentities = (signal) => request('/api/v1/admin/external-identities', {signal});
export const updateExternalIdentity = (userId, access, signal) => request(
    `/api/v1/admin/external-identities/${encodeURIComponent(userId)}/access`, {method: 'PUT', body: access, signal});
export const createUser = (user, signal) => request('/api/v1/admin/users', {method: 'POST', body: user, signal});
export const setUserPassword = (username, password, signal) => request(`/api/v1/admin/users/${encodeURIComponent(username)}/password`,
    {method: 'PUT', body: {password}, signal});
export const setUserState = (username, state, signal) => request(`/api/v1/admin/users/${encodeURIComponent(username)}/state`,
    {method: 'PUT', body: {state}, signal});
export const deleteUser = (username, signal) => request(`/api/v1/admin/users/${encodeURIComponent(username)}`,
    {method: 'DELETE', signal});
export const getMachines = (signal) => request('/api/v1/admin/machines', {signal});
export const getGeoIp = (signal) => request('/api/v1/admin/geoip', {signal});
export const getAlertingSettings = (signal) => request('/api/v1/admin/alerts', {signal});
export const createAlertingSettings = (settings, signal) => request('/api/v1/admin/alerts',
    {method: 'POST', body: settings, signal});
export const updateAlertingSettings = (id, settings, signal) => request(`/api/v1/admin/alerts/${encodeURIComponent(id)}`,
    {method: 'PUT', body: settings, signal});
export const deleteAlertingSettings = (id, signal) => request(`/api/v1/admin/alerts/${encodeURIComponent(id)}`,
    {method: 'DELETE', signal});
export const testAlertingSettings = (settings, signal) => request('/api/v1/admin/alerts/test',
    {method: 'POST', body: settings, signal});
export const createMachine = (machine, signal) => request('/api/v1/admin/machines', {
    method: 'POST',
    body: machine,
    signal
});
export const setMachineIdentity = (username, instanceId, signal) => request(`/api/v1/admin/machines/${encodeURIComponent(username)}`,
    {method: 'PUT', body: {instanceId}, signal});
export const setMachineProducer = (username, producer, signal) => request(
    `/api/v1/admin/machines/${encodeURIComponent(username)}/producer`, {method: 'PUT', body: {producer}, signal});
export const deleteMachine = (username, signal) => request(`/api/v1/admin/machines/${encodeURIComponent(username)}`,
    {method: 'DELETE', signal});
export const createMachineToken = (username, token, signal) => request(`/api/v1/admin/machines/${encodeURIComponent(username)}/tokens`,
    {method: 'POST', body: token, signal});
export const revokeMachineToken = (username, tokenId, signal) => request(
    `/api/v1/admin/machines/${encodeURIComponent(username)}/tokens/${encodeURIComponent(tokenId)}`, {
        method: 'DELETE',
        signal
    });
export const getFirewallFeedTokens = (signal) => request('/api/v1/admin/firewall-feeds/tokens', {signal});
export const getAllowlistedIpStates = (signal) => request('/api/v1/admin/ip-state/allowlisted', {signal});
export const saveAllowlistedIp = (entry, signal) => request('/api/v1/admin/ip-state/allowlisted', {
    method: 'PUT', body: entry, signal
});
export const removeAllowlistedIp = (ip, signal) => {
    const query = new URLSearchParams({ip});
    return request(`/api/v1/admin/ip-state/allowlisted?${query}`, {method: 'DELETE', signal});
};
export const getIpManagementState = (ip, signal) => request(
    `/api/v1/admin/ip-state?ip=${encodeURIComponent(ip)}`, {signal});
export const setIpManagementState = (state, signal) => request('/api/v1/admin/ip-state', {
    method: 'PUT', body: state, signal
});
export const createFirewallFeedToken = (token, signal) => request('/api/v1/admin/firewall-feeds/tokens', {
    method: 'POST', body: token, signal
});
export const revokeFirewallFeedToken = (tokenId, signal) => request(
    `/api/v1/admin/firewall-feeds/tokens/${encodeURIComponent(tokenId)}`, {method: 'DELETE', signal});
