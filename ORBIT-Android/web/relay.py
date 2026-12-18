"""Run with Python 3.10+ and websockets 16 on a trusted Wi-Fi network."""
import asyncio
import json
import re
import socket
from pathlib import Path
from http import HTTPStatus

from websockets.asyncio.server import serve
from websockets.exceptions import ConnectionClosed

game = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/index.html').read_bytes()
rooms = {}

def http(connection, request):
    if request.path in ('/', '/index.html'):
        response = connection.respond(HTTPStatus.OK, game.decode('utf-8'))
        del response.headers['Content-Type']
        response.headers['Content-Type'] = 'text/html; charset=utf-8'
        response.headers['Cache-Control'] = 'no-store'
        return response
    if request.headers.get('Origin') != 'http://' + request.headers['Host']:
        return connection.respond(HTTPStatus.FORBIDDEN, 'Use the local game page')
    if not re.fullmatch('/orbit/(host|join)/[A-Z0-9]{3,6}', request.path):
        return connection.respond(HTTPStatus.NOT_FOUND, 'Unknown room')

async def handle(ws):
    _, _, role, code = ws.request.path.split('/')
    if role == 'host':
        if code in rooms:
            return await ws.close(4001, 'Room in use')
        peers = rooms[code] = [ws]
    else:
        peers = rooms.get(code)
        if not peers or len(peers) != 1:
            return await ws.close(4002, 'Room missing or full')
        peers.append(ws)
    try:
        if role == 'host':
            await ws.send(json.dumps(dict(event='waiting', address='Web LAN')))
        else:
            for peer in peers:
                await peer.send('{"event":"connected"}')
        async for frame in ws:
            if not isinstance(frame, str) or len(peers) != 2:
                continue
            obj = json.loads(frame)
            if (isinstance(obj, dict) and 'event' not in obj and obj.get('room') == code
                    and obj.get('kind') in ('pilot', 'bye', 'record')):
                await peers[1 if role == 'host' else 0].send(frame)
    except (ConnectionClosed, ValueError):
        pass
    finally:
        if rooms.get(code) is peers:
            del rooms[code]
            for peer in peers:
                if peer is not ws:
                    await peer.close(4003, 'Peer left · Start a new link')

async def main():
    async with serve(handle, '0.0.0.0', 4179, process_request=http, max_size=32768, compression=None):
        print('Open http://<computer Wi-Fi IPv4>:4179/ on both devices. Local test http://127.0.0.1:4179/', flush=True)
        await asyncio.Future()

if __name__ == '__main__':
    asyncio.run(main())
