#!/bin/sh
set -e

NODES="127.0.0.1:7000 127.0.0.1:7001 127.0.0.1:7002 127.0.0.1:7003 127.0.0.1:7004 127.0.0.1:7005 127.0.0.1:7006 127.0.0.1:7007 127.0.0.1:7008"

state=$(redis-cli -p 7000 cluster info | grep cluster_state | tr -d '\r')
if [ "$state" = "cluster_state:ok" ]; then
  echo "Cluster already initialized, skipping."
  exit 0
fi

# --cluster-replicas 2: with 9 addresses this makes 3 masters (nodes 0-2),
# each assigned 2 of the remaining 6 as replicas.
redis-cli --cluster create $NODES --cluster-replicas 2 --cluster-yes
