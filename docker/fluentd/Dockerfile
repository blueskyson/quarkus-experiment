FROM fluent/fluentd:v1.16-debian-1

USER root
# Pin the elasticsearch client gem to the 7.x line: fluent-plugin-elasticsearch
# otherwise pulls in elasticsearch 9.x, whose client sends API-compatibility
# headers that our Elasticsearch 8.15.3 server rejects (media_type_header_exception).
RUN gem install elasticsearch -v 7.17.10 --no-document \
    && gem install fluent-plugin-elasticsearch --no-document -v 5.4.3
USER fluent

COPY conf/fluent.conf /fluentd/etc/fluent.conf
