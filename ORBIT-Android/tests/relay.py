import asyncio, json, subprocess, sys
from pathlib import Path
from urllib.request import urlopen
from websockets.asyncio.client import connect
from websockets.exceptions import ConnectionClosed

url='http://127.0.0.1:4179'
def peer(role):
    return connect('ws://127.0.0.1:4179/orbit/'+role+'/TEST',origin=url)

async def test():
    assert b'window.CoopBridge' in urlopen(url, timeout=3).read()
    async with peer('host') as host:
        assert 'waiting' in await host.recv()
        async with peer('join') as guest:
            for client in (guest,host):
                assert 'connected' in await client.recv()
            async with peer('join') as extra:
                try:
                    await extra.recv()
                    raise AssertionError('third peer admitted')
                except ConnectionClosed:
                    pass
            for i in range(30):
                for a,b in ((host,guest),(guest,host)):
                    msg=json.dumps(dict(kind='pilot',room='TEST',data=dict(x=i)))
                    await a.send(msg)
                    assert await b.recv()==msg
                await asyncio.sleep(1/15)
            print('Passed relay, host, join, bidirectional messages and third-player rejection')
if __name__=='__main__':
    server=subprocess.Popen([sys.executable,str(Path(__file__).resolve().parents[1]/'web/relay.py')],stdout=subprocess.PIPE)
    try:
        assert server.stdout.readline()
        asyncio.run(asyncio.wait_for(test(),10))
    finally:
        server.terminate()
        server.wait()
