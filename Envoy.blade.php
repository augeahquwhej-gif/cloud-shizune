@servers(['cloud' => '{{ $host }}'])

@setup
    $path = '/opt/steam-cloud-api';
@endsetup

@task('deploy', ['on' => 'cloud'])
    sudo mkdir -p {{ $path }}
    cd {{ $path }}
    git pull origin {{ $branch ?? 'main' }}
    docker compose up -d --build
@endtask
